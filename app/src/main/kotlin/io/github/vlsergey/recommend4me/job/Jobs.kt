package io.github.vlsergey.recommend4me.job

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.background.Started
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.model.Recommendations
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Job
import io.github.vlsergey.recommend4me.source.JobCancelled
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.resumable
import jakarta.annotation.PreDestroy
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(Jobs::class.java)

enum class JobState {
    IDLE,
    RUNNING,
    CANCELLING,
    DONE,
    CANCELLED,
    FAILED,
}

data class JobProgress(
    val state: JobState = JobState.IDLE,
    val mode: SourceMode? = null,
    val phase: String? = null,
    val phaseStartedAt: Instant? = null,
    val processed: Int = 0,
    val total: Int = 0,
    val newItems: Int = 0,
    val errors: Int = 0,
    /** What the user should know at the end, by the key of its words: "f95zone:job.noCookie" ([Job.message]). */
    val messageKey: String? = null,
    /** Why the job failed, as the code tells it: not words of the interface. */
    val failure: String? = null,
    val loggedIn: Boolean? = null,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
)

/**
 * The scraping jobs of the sources, one at a time per source, each on a thread of its own: the source's own work, then
 * the vectors of the texts it wrote and a training of the content type.
 *
 * A JOB OF THE WHOLE CATALOGUE GOES ON AFTER A RESTART ([resumable]): it is remembered as running
 * (`job.<source>.running`) until the source's own work of it ends or the user stops it, and started again on the next
 * start. What follows the source's work — the vectors, the training — is not: a job read to its end whose training
 * failed was read again from its start at every start (2026-11-17).
 */
@Service
class Jobs(
    private val stores: Stores,
    private val contexts: SourceContexts,
    private val settings: Settings,
    private val recommendations: Recommendations,
    private val background: Background,
) {
    private val runs = ConcurrentHashMap<String, Run>()

    /** The threads of the jobs begun, by their source: one at a time a source. */
    private val begun = ConcurrentHashMap<String, Started>()

    @Volatile private var shuttingDown = false

    /** A job's state as the interface sees it, and the plugin's handle on it. */
    private inner class Run(val sourceId: String, val mode: SourceMode) : Job {
        @Volatile
        var progress = JobProgress(state = JobState.RUNNING, mode = mode, startedAt = Instant.now())
            private set

        /** The job asked to stop: its plugin sees it at its next checkpoint. */
        @Volatile override var cancelled = false

        /** The phase under way told in the log too, once a minute, with when it is expected to end. */
        private var logged: LoggedProgress? = null

        @Synchronized
        fun update(change: (JobProgress) -> JobProgress) {
            progress = change(progress)
        }

        @Synchronized
        override fun phase(name: String, total: Int, processed: Int) {
            logged?.endedIfLong()
            logged =
                LoggedProgress(log, "$sourceId: the phase $name of the job", total.toLong()).also {
                    it.advance(processed.toLong())
                }
            update { it.copy(phase = name, phaseStartedAt = Instant.now(), processed = processed, total = total) }
        }

        @Synchronized
        override fun progress(processed: Int, total: Int?) {
            val was = this.progress.processed
            logged?.let { l ->
                total?.let { l.totalKnown(it.toLong()) }
                l.advance((processed - was).toLong())
            }
            update { it.copy(processed = processed, total = total ?: it.total) }
        }

        /** The job ended: its last phase's end told, of one long enough to have told its progress. */
        @Synchronized
        fun ended() {
            logged?.endedIfLong()
            logged = null
        }

        override fun found(newItems: Int) = update { it.copy(newItems = it.newItems + newItems) }

        override fun error(message: String) {
            log.warn("{}: {}", sourceId, message)
            update { it.copy(errors = it.errors + 1) }
        }

        override fun message(key: String?) {
            val source = stores.source(sourceId)?.source
            if (key != null && source != null && key !in source.messages)
                log.warn("{}: the job left the message '{}' the source does not declare", sourceId, key)
            update { it.copy(messageKey = key?.let { k -> I18nKeys.qualified(sourceId, I18nKeys.job(k)) }) }
        }

        override fun session(loggedIn: Boolean?) = update { it.copy(loggedIn = loggedIn) }

        // A BOUNDARY: a checkpoint is a courtesy along a job's way — whatever it throws is logged, the job goes on
        @Suppress("TooGenericExceptionCaught")
        override fun checkpoint() {
            try {
                val store = stores.source(sourceId) ?: return
                recommendations.retrain(store.type)
            } catch (e: Exception) {
                log.warn("{}: checkpoint failed: {}", sourceId, e.message)
            }
        }

        override fun state(key: String): String? = settings.get("job.$sourceId.$key")

        override fun setState(key: String, value: String?) = settings.set("job.$sourceId.$key", value)
    }

    fun status(sourceId: String): JobProgress = runs[sourceId]?.progress ?: JobProgress()

    /** The mode a job of the source left running at the last stop of the application. */
    fun resumable(sourceId: String): SourceMode? =
        settings.get("job.$sourceId.running")?.let { runCatching { SourceMode.valueOf(it) }.getOrNull() }

    /** Starts a job; false when one of the source runs already or the source has no such mode. */
    @Synchronized
    fun start(sourceId: String, mode: SourceMode): Boolean {
        if (!startable(sourceId, mode)) return false
        val run = Run(sourceId, mode)
        runs[sourceId] = run
        // Remembered as running from its start: a stop before it begins leaves it to go on after the restart
        if (mode.resumable) settings.set("job.$sourceId.running", mode.name)
        begun[sourceId] = background.start("job-$sourceId") { run(run) }
        return true
    }

    /** Whether a job of [mode] may start for the source: the source has such a job, and none of its runs already. */
    private fun startable(sourceId: String, mode: SourceMode): Boolean {
        val modes = stores.source(sourceId)?.source?.catalogueJobs?.modes.orEmpty()
        val current = runs[sourceId]?.progress?.state
        return mode in modes && current != JobState.RUNNING && current != JobState.CANCELLING
    }

    @Synchronized
    fun cancel(sourceId: String) {
        val run = runs[sourceId] ?: return
        // Asked and changed at once: a job ending meanwhile is not made "cancelling" after it ended, never to start
        // again
        run.update {
            if (it.state != JobState.RUNNING) it
            else {
                run.cancelled = true
                it.copy(state = JobState.CANCELLING)
            }
        }
    }

    // A BOUNDARY: a job runs a plugin's code on a thread of its own — whatever it throws is logged and shown as the
    // job's failure, never lost with the thread
    @Suppress("TooGenericExceptionCaught")
    private fun run(run: Run) {
        val store = stores.source(run.sourceId) ?: return
        val jobs = store.source.catalogueJobs ?: return
        val whole = run.mode.resumable
        try {
            jobs.scrape(run.mode, contexts.of(store.id), run)
            run.checkCancelled()
            if (whole) settings.set("job.${run.sourceId}.running", null)
            run.phase("scoring")
            recommendations.retrain(store.type)
            run.update { it.copy(state = JobState.DONE, finishedAt = Instant.now()) }
        } catch (_: JobCancelled) {
            // Stopped by the user: it waits for the user to resume it
            if (whole && !shuttingDown) settings.set("job.${run.sourceId}.running", null)
            run.update { it.copy(state = JobState.CANCELLED, finishedAt = Instant.now()) }
        } catch (e: Exception) {
            log.error("{}: the job failed", run.sourceId, e)
            // The failure as the code tells it: no words of the interface
            run.update {
                it.copy(
                    state = JobState.FAILED,
                    failure = e.message ?: e.javaClass.simpleName,
                    finishedAt = Instant.now(),
                )
            }
        } finally {
            run.ended()
        }
    }

    /** A job of the whole catalogue the last run of the application left unfinished goes on. */
    @Order(RESUME_ORDER)
    @EventListener(ApplicationReadyEvent::class)
    fun resume() {
        stores.sources.forEach { s ->
            resumable(s.id)?.let { mode ->
                log.info("{}: resuming the job {}", s.id, mode)
                start(s.id, mode)
            }
        }
    }

    /**
     * Every job asked to stop, and waited for till it does at its next look at being cancelled — before the databases
     * close. Not interrupted: an interrupt in the middle of a database's reading closes its file under it, and the
     * application's stop once hung on a database left so (2026-11-17). Interrupted only of a job that would not stop in
     * [STOP_WAIT].
     */
    @PreDestroy
    fun shutdown() {
        shuttingDown = true
        runs.values.forEach { it.cancelled = true }
        val until = System.nanoTime() + STOP_WAIT.toNanos()
        begun.values.forEach { job ->
            val left = until - System.nanoTime()
            if (left <= 0 || !job.await(Duration.ofNanos(left))) job.interrupt()
        }
    }

    private companion object {
        /** How long the stop of the application waits for the jobs to stop at their next look at being cancelled. */
        private val STOP_WAIT: Duration = Duration.ofSeconds(30)

        /**
         * The place of [resume] among the listeners of the application's start: after those that make the catalogue
         * ready to be read (of orders up to 6), before the sources' own background work (20).
         */
        const val RESUME_ORDER = 10
    }
}
