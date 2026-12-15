package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.TasksApi
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskLastRun
import io.github.vlsergey.recommend4me.api.model.TaskPause
import io.github.vlsergey.recommend4me.api.model.TaskPlanned
import io.github.vlsergey.recommend4me.api.model.TaskQueue
import io.github.vlsergey.recommend4me.api.model.TaskReason
import io.github.vlsergey.recommend4me.api.model.TaskReasonKey
import io.github.vlsergey.recommend4me.api.model.TaskResult
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.api.model.TaskRow
import io.github.vlsergey.recommend4me.api.model.TaskRunning
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE QUEUE OF THE BACKGROUND WORKS, for the page of the background works: a row of every kind of work and of what it
 * is of, as the queue keeps it ([TaskRecords.rows]) — planned or waiting its turn, running, its last run, how long its
 * last runs took, what its next run goes on from —, and whether the user paused them ([pause]); and one work as it
 * stands, for a screen waiting on it.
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
        val running = tasks.running
        val waiting = tasks.waiting
        val planned = tasks.planned
        val kept = records.rows()
        val durations = kept.associate { it.work to it.durations }
        val known = kept.map { it.work }.toSet()
        // A work waiting its turn of no plan is kept as it begins: its row told of what there is
        val unkept = (waiting.map { it.work } + listOfNotNull(running?.work)).distinct().filter { it !in known }
        val rows =
            (kept + unkept.map { KeptTask(it, null, null, null, emptyList()) }).map { row ->
                rowOf(row, running?.takeIf { it.work == row.work }, waiting, planned)
            }
        val works =
            records.runs().map { it.toApi() } +
                (listOfNotNull(running).map { it.toApi(QueuedTask.State.RUNNING) } +
                        waiting.map { it.toApi(QueuedTask.State.WAITING) } +
                        planned.map { it.toApi() })
                    .map { it.copy(expectedMillis = expected(durations[workOf(it)].orEmpty())) }
        val last = kept.mapNotNull { it.last?.toApi() }
        return ResponseEntity.ok(TaskQueue(rows, pause.paused, works, last))
    }

    override fun pauseTasks(taskPause: TaskPause): ResponseEntity<TaskPause> {
        pause.pause(taskPause.paused)
        return ResponseEntity.ok(TaskPause(pause.paused))
    }

    /**
     * The work as it stands: running, waiting, planned — a run to come before the last done —, else the last run of it
     * done; none of a work neither to come nor ever done. A work of a source is named by the source alone.
     */
    override fun getTask(what: TaskKind, type: String?, source: String?): ResponseEntity<QueuedTask> {
        val work = Task(QueueKind.of(what), type.takeIf { source == null }, source)
        val toCome =
            tasks.running?.takeIf { it.work == work }?.toApi(QueuedTask.State.RUNNING)
                ?: tasks.waiting.firstOrNull { it.work == work }?.toApi(QueuedTask.State.WAITING)
                ?: tasks.planned.firstOrNull { it.work == work }?.toApi()
        val found = toCome ?: records.lastRun(work)?.toApi()
        return found?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()
    }

    /** The row of a kind of work as the page shows it: what of it runs, waits or is planned now, of the queue. */
    private fun rowOf(
        row: KeptTask,
        running: RunningTask?,
        waiting: List<RunningTask>,
        planned: List<PlannedTask>,
    ): TaskRow {
        val work = row.work
        val turn = waiting.indexOfFirst { it.work == work }
        val plan = planned.firstOrNull { it.work == work }
        val stage = stages[work.kind]
        val type = row.type ?: work.type ?: work.source?.let(stores::source)?.type
        return TaskRow(
            what = work.what,
            durations = row.durations,
            inPortions = stage != null,
            type = type,
            source = work.source,
            planned =
                when {
                    turn >= 0 ->
                        waiting[turn].let {
                            TaskPlanned(utc(it.since), it.priority, reasonsOf(it.reasons), turn = turn + 1)
                        }
                    plan != null -> TaskPlanned(utc(plan.since), plan.priority, reasonsOf(plan.reasons), utc(plan.due))
                    else -> null
                },
            running = running?.let { TaskRunning(utc(it.since), it.step?.first, it.step?.second, it.progress) },
            last =
                row.last?.let {
                    TaskLastRun(
                        utc(it.began),
                        utc(it.ended),
                        when {
                            it.givenUp -> TaskLastRun.Outcome.GIVEN_UP
                            it.failed -> TaskLastRun.Outcome.FAILED
                            else -> TaskLastRun.Outcome.DONE
                        },
                        it.wentOn,
                        it.results.map { (key, value) -> TaskResult(TaskResultKey.forValue(key), value) },
                    )
                },
            nextAnchor = if (stage != null) currentAsOf(work, type) else (plan?.since ?: row.nextAnchor)?.let(::utc),
        )
    }

    /** The work a [queued] one of the page names. */
    private fun workOf(queued: QueuedTask) =
        Task(QueueKind.of(queued.what), queued.type.takeIf { queued.source == null }, queued.source)

    /**
     * Of a task over the works, the date the values of its stage of every work are current as of
     * ([StagePortions.currentAsOf]); none of another work, or of a stage of a work never done.
     */
    private fun currentAsOf(work: Task<*>, type: String?): OffsetDateTime? {
        val stage = stages[work.kind]
        val at = if (stage == null || type == null) null else portions.currentAsOf(stage, type)
        return at?.takeIf { it > Instant.EPOCH }?.let(::utc)
    }

    private fun FinishedTask.toApi() =
        queued(work, QueuedTask.State.FINISHED, began, reasons)
            .copy(
                ended = utc(ended),
                failed = failed,
                givenUp = givenUp,
                wentOn = wentOn,
            )

    private fun PlannedTask.toApi() =
        queued(work, QueuedTask.State.PLANNED, since, reasons).copy(due = utc(due), priority = priority)

    private fun RunningTask.toApi(state: QueuedTask.State) =
        queued(work, state, since, reasons)
            .copy(
                priority = priority,
                progress = progress,
                step = step?.first,
                stepOf = step?.second,
            )

    /** A work as the page shows it. */
    private fun queued(work: Task<*>, state: QueuedTask.State, since: Instant, reasons: Map<String, Int>): QueuedTask {
        val type = work.type ?: work.source?.let(stores::source)?.type
        return QueuedTask(
            what = work.what,
            state = state,
            type = type,
            source = work.source,
            inPortions = stages[work.kind] != null,
            since = utc(since),
            currentAsOf = currentAsOf(work, type),
            reasons = reasonsOf(reasons),
        )
    }

    private companion object {
        fun utc(at: Instant): OffsetDateTime = at.atOffset(ZoneOffset.UTC)

        /** The runs whose mean a work to come is expected to take. */
        const val MEAN_OF = 3

        /** How long a work is expected to take: the mean of its last runs not given up ([durations]); none of none. */
        fun expected(durations: List<Long>): Long? =
            durations.take(MEAN_OF).takeIf { it.isNotEmpty() }?.average()?.toLong()

        fun reasonsOf(reasons: Map<String, Int>) = reasons.map { (key, count) ->
            TaskReason(TaskReasonKey.forValue(key), count)
        }
    }
}
