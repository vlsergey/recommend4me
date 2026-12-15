package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.TasksApi
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPause
import io.github.vlsergey.recommend4me.api.model.TaskQueue
import io.github.vlsergey.recommend4me.api.model.TaskReason
import io.github.vlsergey.recommend4me.api.model.TaskReasonKey
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE QUEUE OF THE BACKGROUND WORKS, for the page of the background works: what runs, what waits — in the order it will
 * run, the works the user asked for first — what is planned, and why, and whether the user paused them ([pause]); and
 * one work as it stands, for a screen waiting on it.
 */
@RestController
class TasksController(
    private val tasks: Tasks,
    private val records: TaskRecords,
    private val stores: Stores,
    private val pause: BackgroundPause,
    private val portions: StagePortions,
    owners: List<StageWork>,
) : TasksApi {
    /** The stage every kind of the tasks over the works does. */
    private val stages = owners.associate { it.kind to it.stage }

    override fun listTasks(): ResponseEntity<TaskQueue> {
        val finished = records.runs().map { it.toApi() }
        val running = listOfNotNull(tasks.running).map { it.toApi(QueuedTask.State.RUNNING) }
        val waiting = tasks.waiting.map { it.toApi(QueuedTask.State.WAITING) }
        val planned = tasks.planned.map { it.toApi() }
        val last = records.lastOfEach().map { it.toApi() }
        return ResponseEntity.ok(TaskQueue(pause.paused, finished + running + waiting + planned, last))
    }

    override fun pauseTasks(taskPause: TaskPause): ResponseEntity<TaskPause> {
        pause.pause(taskPause.paused)
        return ResponseEntity.ok(TaskPause(pause.paused))
    }

    /**
     * The work as it stands: running, waiting, planned — a run to come before the last done —, else the last run of it
     * done; none of a work neither to come nor among the last done.
     */
    override fun getTask(
        what: TaskKind,
        type: String?,
        source: String?,
        facet: String?,
        item: Long?,
    ): ResponseEntity<QueuedTask> {
        val work = Task(QueueKind.of(what), type, source, facet, item)
        val found =
            tasks.running?.takeIf { it.work == work }?.toApi(QueuedTask.State.RUNNING)
                ?: tasks.waiting.firstOrNull { it.work == work }?.toApi(QueuedTask.State.WAITING)
                ?: tasks.planned.firstOrNull { it.work == work }?.toApi()
                ?: records.lastRun(work)?.toApi()
        return found?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()
    }

    private fun FinishedTask.toApi() =
        queued(work, QueuedTask.State.FINISHED, began, reasons)
            .copy(
                ended = ended.atOffset(ZoneOffset.UTC),
                failed = failed,
                givenUp = givenUp,
                wentOn = wentOn,
            )

    private fun PlannedTask.toApi() =
        queued(work, QueuedTask.State.PLANNED, since, reasons)
            .copy(
                due = due.atOffset(ZoneOffset.UTC),
                priority = priority,
            )

    private fun RunningTask.toApi(state: QueuedTask.State) =
        queued(work, state, since, reasons)
            .copy(
                priority = priority,
                progress = progress,
                step = step?.first,
                stepOf = step?.second,
            )

    /** A work as the page shows it; one not done with how long it is expected to take. */
    private fun queued(work: Task<*>, state: QueuedTask.State, since: Instant, reasons: Map<String, Int>): QueuedTask {
        val source = work.source?.let(stores::source)
        val def = work.facet?.let { f -> source?.schema?.facets?.firstOrNull { it.key == f } }
        return QueuedTask(
            what = work.what,
            state = state,
            type = work.type ?: source?.type,
            source = work.source,
            facet = work.facet,
            labelKey = def?.let { I18nKeys.facetLabel(source!!.id, it) },
            item = work.item,
            inPortions = stages[work.kind] != null,
            since = since.atOffset(ZoneOffset.UTC),
            expectedMillis = if (state == QueuedTask.State.FINISHED) null else records.expected(work),
            currentAsOf = currentAsOf(work),
            reasons = reasons.map { (key, count) -> TaskReason(TaskReasonKey.forValue(key), count) },
        )
    }

    /**
     * Of a task over the works, the date the values of its stage of every work are current as of
     * ([StagePortions.currentAsOf]); none of another work, or of a stage of a work never done.
     */
    private fun currentAsOf(work: Task<*>): OffsetDateTime? {
        val stage = stages[work.kind]
        val type = work.type
        val at = if (stage == null || type == null) null else portions.currentAsOf(stage, type)
        return at?.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC) }
    }
}
