package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskReasonKey
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.api.model.TaskStep
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.database.WholeReads
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(Tasks::class.java)

/**
 * What a work does — [what], a key the interface words as "tasks.<what>" — and of what: common to every work and site,
 * a content type, or a source, named by itself (owner, 2026-12-15: "the key is the code, the type of the source and the
 * key of the source"). The anchor is a position within a task and does not change its identity.
 */
data class Task<out K : QueueKind>(val kind: K, val type: String? = null, val source: String? = null) {
    init {
        require(type == null || source == null) { "A work of a source is named by the source alone: $type/$source" }
        val scope =
            when {
                source != null -> TaskScope.SOURCE
                type != null -> TaskScope.TYPE
                else -> TaskScope.COMMON
            }
        require(scope == kind.scope) { "A work of $kind is of ${kind.scope.value}, not of ${scope.value}" }
    }

    /** The kind of the work as the interface and the records name it. */
    val what: TaskKind
        get() = kind.what

    override fun toString() = listOfNotNull(type, source).joinToString("/").ifEmpty { "all" } + ": " + kind
}

/**
 * A work waiting or running: since when, and why — the changes that asked for it, by the key the interface words as
 * "tasks.reason.<key>", each with how many times it came — and its [priority].
 */
class RunningTask(
    val work: Task<*>,
    val since: Instant,
    val reasons: Map<String, Int>,
    val priority: TaskPriority,
    /** Opaque position chosen by the owner of this task. Null starts at the beginning. */
    val anchor: String?,
) {
    /** What it told it made so far ([result]): by a key the interface words, its value. */
    internal val results = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * What the work made, told by it as it goes: [value] added to what it told of the [key] — kept with its run, shown
     * on the page of the background works (owner, 2026-12-15: "the anchor, the dates and the results — the statistics —
     * of the previous run").
     */
    fun result(key: TaskResultKey, value: Long) {
        results.merge(key.value, value, Long::plus)
    }

    /** Of a work that tells it ([Tasks.progress]), how much of it is done: a share; none of one that does not. */
    @Volatile var progress: Double? = null

    /** Of a work of several steps, the step it is at, and the key of the words of what the step is of. */
    @Volatile var step: Pair<TaskStep, String?>? = null

    /** Of a work that left a tail ([Tasks.again]): why it goes on, how many times. */
    @Volatile internal var again: Again? = null
}

/** A tail a work left ([Tasks.again]): planned again for the [reason], [count] times. */
internal class Again(val reason: String, val count: Int, val anchor: String?)

/**
 * A work planned for later: when it is due (it may be put off by newer changes), since when it is planned, why, and its
 * priority.
 */
class PlannedTask(
    val work: Task<*>,
    val due: Instant,
    val since: Instant,
    val reasons: Map<String, Int>,
    val priority: TaskPriority,
    val anchor: String?,
)

/**
 * A work done: what it went on from ([anchor]), when it was planned ([plannedSince]), when it began and ended, why it
 * ran, what it told it made ([results]), whether it failed — or was [givenUp]: newer data came while it ran, and it is
 * done again on them (a [CancellationException]), no failure. And whether it [wentOn], leaving the rest to the run
 * planned again ([Tasks.again]); one that did not went to the end of its works. /
 */
class FinishedTask(
    val work: Task<*>,
    val plannedSince: Instant,
    val began: Instant,
    val ended: Instant,
    val reasons: Map<String, Int>,
    val results: Map<String, Long>,
    val failed: Boolean,
    val givenUp: Boolean,
    val wentOn: Boolean,
    val anchor: String? = null,
)

/**
 * ONE COMPUTATION AT A TIME. Urgent work the user awaits, such as an explicit training request or the held-out model of
 * a graded work, goes ahead of all background work. Automatic updates after edits and batches over works or chapters
 * share the background priority. Each priority runs in arrival order. A task already running can yield between batches
 * ([outranked]). The training of the grades and of interest, a model that had not seen a graded work, the suggesters of
 * the facets and the chances after the user's answers, the comparisons of methods, the counting and the vectors of the
 * tags, the reranker reading pairs, the vectors of texts, chapters, pictures and sets, the index of the search. The
 * heavy ones read 27 718 games with their vectors, a gigabyte and more; eight at once — a training in the background,
 * the held-out models of the pages opened meanwhile — ran the heap out (2026-10-15); and the user wants no computation
 * beside another (2026-10-15). Whoever asks waits its turn here — a background thread, never a request of the browser
 * ([Requests]): a request plans the work and answers with what there is. Only what is not a computation goes outside
 * it: reading pages and pictures from the sites, compacting files.
 *
 * Reentrant: a work asking for another inside it goes on. Taken before any lock of its own — a lock held while waiting
 * here would hold up whoever runs.
 *
 * The works wait by their priorities alone ([Turns.ORDER]): a work of a lower one waits as long as works of a higher
 * one come.
 *
 * AND WHAT IS PLANNED, AND WHY — THE ONE WAY THE BACKGROUND IS SCHEDULED: the works after the changes that ask for them
 * ([plan]) — a grade, an answer, a tag — are planned here with their reasons and what they do, begun here when due
 * ([Plans]); planned again before they begin, they are done once. What a work is, when it is due, since when and why is
 * kept in the [records] from its plan to its end: a work a stop or a crash left undone is planned again at the next
 * start by its owner, of its kind ([left]). The last run of every work is kept there too ([TaskRecords.ran]).
 */
@Component
class Tasks(background: Background, private val records: TaskRecords) {
    /** Whose turn it is: the works waiting their turn and the thread holding it. */
    internal val turns = Turns()
    private val plans = Plans(turns, background, records)

    @Volatile private var current: RunningTask? = null

    init {
        // Paused by the user before the last stop: paused still, nothing planned at the start begun
        if (records.paused) turns.paused = true
    }

    /**
     * Whether the user paused the background works: no work begins — those planned stay planned, those waiting their
     * turn wait — and the one running, of those that can go on from where they stop, gives way at its next step
     * ([outranked]); one that cannot runs to its end. Let go on, those that came due meanwhile begin at once, by their
     * priorities. Kept, so a start leaves them as they were (owner, 2026-12-06: "make it possible to pause every
     * background work, and to resume it, from the page of the background works").
     */
    var paused: Boolean
        get() = turns.paused
        set(paused) {
            records.paused = paused
            turns.paused = paused
            if (!paused) plans.resume()
            log.info(if (paused) "The background works are paused" else "The background works go on")
        }

    /**
     * The kinds of the works that begin, of a run of some stages alone
     * ([io.github.vlsergey.recommend4me.worklist.StageRun]); null of every kind: the works of the others stay planned
     * or waiting, kept in the queue for the next start, and so does what the run plans of them. Changed, the works
     * planned of the kinds admitted begin when due — at once of those past due.
     */
    var admitted: Set<QueueKind>?
        get() = turns.admitted
        set(kinds) {
            turns.admitted = kinds
            plans.resume()
        }

    /**
     * THE APPLICATION STOPS, BEFORE ITS FILES CLOSE: no work planned or waiting begins any more, and the one running is
     * waited for up to [wait] — never a database closed under a transaction of a work (2026-11-18: a work running on as
     * the files closed left one unfinished, and the file written anew at the next start would not open).
     */
    fun close(wait: Duration) {
        turns.close()
        val until = System.nanoTime() + wait.toNanos()
        while (current != null && System.nanoTime() < until) Thread.sleep(CLOSE_LOOK_MS)
        current?.let { log.warn("{} still running as the application stops", it.work) }
    }

    /**
     * Runs [body] once every work asked for before it is done; answers what it answers. Its [reasons]; when null, those
     * of the work planned alike, if any — which it is then, no longer planned. Inside another work it is a part of that
     * one: a work planned alike stays planned, made of changes the running one may have read before.
     *
     * ALIKE WORKS ARE ONE: asked while a work alike still waits its turn, it is not queued a second time — the caller
     * waits for that one and answers what it answers, its reasons added to it; it begins on the data as they are then,
     * the newer change too. A work alike already running is not joined: it read the data before the change, so the work
     * is queued again. A caller whose work is more than its [Task] tells — a batch of its own ids — passes [joinAlike]
     * false.
     *
     * Its [priority] ([TaskPriority]); when null, that of the work planned alike, else the inherited
     * ([InheritedPriority]). A work alike it joins is put ahead with it.
     */
    fun <T> run(
        work: Task<KeyedKind>,
        reasons: Map<String, Int>? = null,
        joinAlike: Boolean = true,
        priority: TaskPriority? = null,
        body: () -> T,
    ): T = runOf(work, reasons, joinAlike, priority) { byKeys(body) }

    /** A work reading everything run as [run] runs one, its [body] given what reads whole ([WholeReads]). */
    fun <T> run(
        work: Task<WholeKind>,
        reasons: Map<String, Int>? = null,
        joinAlike: Boolean = true,
        priority: TaskPriority? = null,
        body: (WholeReads) -> T,
    ): T = runOf(work, reasons, joinAlike, priority) { whole(body) }

    private fun <T> runOf(
        work: Task<*>,
        reasons: Map<String, Int>?,
        joinAlike: Boolean,
        priority: TaskPriority?,
        body: () -> T,
    ): T {
        Requests.refuseWaiting(work)
        // A work asking for another inside it goes on: the turn is its own, the other's input its own too
        if (turns.heldHere()) return body()
        val plan = if (reasons == null) plans.take(work) else null
        val ranked = InheritedPriority.of(priority ?: plan?.priority)
        val (entry, own) = turns.enter(work, reasons ?: plan?.reasons.orEmpty(), joinAlike, ranked, plan?.anchor)
        return try {
            if (own) InheritedPriority.under(entry.priority) { runOwn(entry, plan?.since, body, null) }
            else entry.answer()
        } finally {
            plan?.let(plans::ended)
        }
    }

    /**
     * Runs [body] as the work [entry], the caller's own, once its turn comes: what it answers, or its failure, handed
     * to the callers joined to it as well. Record the plan date separately from the position at which it began.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun <T> runOwn(entry: Waiter, plannedSince: Instant?, body: () -> T, goesOn: ((Again) -> Unit)?): T {
        turns.take(entry)
        try {
            val waited = Duration.between(entry.since, Instant.now())
            if (waited > NOTED) log.info("{} waited {} s for the works before it", entry.work, waited.toSeconds())
            val began = Instant.now()
            val running = RunningTask(entry.work, began, entry.reasons, entry.priority, entry.anchor)
            current = running
            records.began(entry.work)
            var failed = true
            var givenUp = false
            try {
                return body().also {
                    failed = false
                    entry.result.complete(it)
                    running.again?.let { goesOn?.invoke(it) }
                }
            } catch (e: CancellationException) {
                failed = false
                givenUp = true
                entry.result.completeExceptionally(e)
                throw e
            } catch (e: Throwable) {
                // Of the application stopping — its files closed under the work — the work is given up, not failed: it
                // stays in the queue and is done at the next start (owner, 2026-11-19: "errors in the queue")
                if (turns.closed) {
                    failed = false
                    givenUp = true
                }
                // A RELAY, NOT A CATCH: whatever the work throws is handed to the callers joined to it and thrown on
                entry.result.completeExceptionally(e)
                throw e
            } finally {
                records.ran(
                    FinishedTask(
                        running.work,
                        plannedSince ?: began,
                        running.since,
                        Instant.now(),
                        running.reasons,
                        running.results.toMap(),
                        failed,
                        givenUp,
                        wentOn = running.again != null,
                        anchor = running.anchor,
                    )
                )
            }
        } finally {
            current = null
            turns.release()
        }
    }

    /** The works the last run left undone planned again, at the start, by how their owners told ([Resumption]). */
    val resumption = Resumption(records)

    /**
     * The [work] planned for [due] — later than planned before, if put off; when null, as planned before, else at once
     * — for one more [reason], [count] times; of its [priority], when null the inherited ([InheritedPriority]). When
     * its turn comes, [body] runs, and [after] of what it answers once the turn is given back: what is told of it — an
     * event whose listeners may do works of their own — is told out of the queue; both of the work's priority,
     * inherited by what they plan. A new plan starts at [anchor], even if the previous plan was already waiting.
     * Planned again before it begins, the newer [body] is the one run. A failure of either is told in the log. /
     */
    fun <T> plan(
        work: Task<KeyedKind>,
        due: Instant?,
        reason: String,
        count: Int = 1,
        priority: TaskPriority? = null,
        anchor: String? = null,
        after: (T) -> Unit = {},
        body: () -> T,
    ) = planOf(work, due, reason, count, priority, Position(anchor), after) { byKeys(body) }

    /** A work reading everything planned as [plan] plans one, its [body] given what reads whole ([WholeReads]). */
    fun <T> plan(
        work: Task<WholeKind>,
        due: Instant?,
        reason: String,
        count: Int = 1,
        priority: TaskPriority? = null,
        anchor: String? = null,
        after: (T) -> Unit = {},
        body: (WholeReads) -> T,
    ) = planOf(work, due, reason, count, priority, Position(anchor), after) { whole(body) }

    private fun <T> planOf(
        work: Task<*>,
        due: Instant?,
        reason: String,
        count: Int,
        priority: TaskPriority?,
        position: Position,
        after: (T) -> Unit,
        body: () -> T,
    ) {
        val reasons = mapOf(TaskReasonKey.forValue(reason).value to count)
        plans.plan(work, due, reasons, InheritedPriority.of(priority), position) { entry, since ->
            InheritedPriority.under(entry.priority) {
                // A tail left: the same work planned again, of the same body and priority, after it — at the end of
                // the works of its priority; a continuation, not a new cause
                val answer =
                    runOwn(entry, since, body) { a ->
                        planOf(work, null, a.reason, a.count, entry.priority, Position(a.anchor, true), after, body)
                    }
                after(answer)
            }
        }
    }

    /**
     * The work running now leaves a tail — a portion done, more left (owner, 2026-11-19: "if a work sees it has a tail,
     * it plans itself again, telling the bound to go on from"): once it ends, it is planned again as it was planned,
     * its body and priority the same, for the [reason], [count] times; going on from what its owner keeps (the queue's
     * keys, its state, the works a sweep did). Of a work run, not planned ([run]), nothing: its caller goes on itself.
     */
    fun again(reason: String, count: Int = 1, anchor: String? = null) {
        current?.again = Again(TaskReasonKey.forValue(reason).value, count, anchor)
    }

    /**
     * How much of the work running now is done, told by it as it goes: a share (user, 2026-11-18: "a report of the
     * progress in per cents"); of a work of several steps, the [step] it is at — of [of], a key of words (the label of
     * a facet), when the step tells it (owner, 2026-11-19: "the training runs for minutes, and what is inside is not
     * clear").
     */
    fun progress(share: Double, step: TaskStep? = null, of: String? = null) {
        current?.let { w ->
            w.progress = share.coerceIn(0.0, 1.0)
            if (step != null) w.step = step to of
        }
    }

    /**
     * Whether the application stops ([close]): a long work asks it between its steps, and gives up with a
     * [CancellationException] — its record kept, it is done again at the next start — before the files close under it.
     */
    val stopping: Boolean
        get() = turns.closed

    /**
     * Whether the work running now is to give way (owner, 2026-11-20: "if a work can stop, and is not of the highest
     * priority, and a work of the highest priority queued below it, ask it to stop"): a work the user asked for waits
     * ([TaskPriority.ASKED]), the one running of a lower priority. A long work that can go on from where it stopped — a
     * task over the works, of what it did not do yet — asks it between its steps, and stops: planned again ([again])
     * for the reason "yielded", after the work it gave way to. And whatever its priority, of the works [paused] by the
     * user: planned again, it waits till they go on. /
     */
    val outranked: Boolean
        get() =
            current?.let { turns.paused || (it.priority != TaskPriority.ASKED && turns.waitsOf(TaskPriority.ASKED)) }
                ?: false

    /** The work running now, none when idle. */
    val running: RunningTask?
        get() = current

    /** The works waiting their turn, in the order they will run: by their priorities, of one the longest waiting. */
    val waiting: List<RunningTask>
        get() = turns.waiting()

    /**
     * Whether the [work] is to be done: planned, waiting its turn or — when [running] counts — running now: what it
     * makes is not made yet. Not of one running: it read the data before, and is done again once planned so.
     */
    fun due(work: Task<*>, running: Boolean = true): Boolean =
        plans.has(work) || turns.waits(work) || (running && current?.work == work)

    /** The works planned, the soonest due first. */
    val planned: List<PlannedTask>
        get() = plans.list()

    private companion object {
        /**
         * The body of a work taking what it is to do by dates or by keys: given nothing that reads whole — what a work
         * around it was given reads nothing within it.
         */
        fun <T> byKeys(body: () -> T): T = WholeReads.withheld(body)

        /** The body of a work reading everything, given what reads whole ([WholeReads]). */
        fun <T> whole(body: (WholeReads) -> T): T = WholeReads.given(body)

        /** A wait worth telling in the log. */
        private val NOTED: Duration = Duration.ofSeconds(2)

        /** How often the stop looks whether the work running has ended. */
        const val CLOSE_LOOK_MS = 50L
    }
}
