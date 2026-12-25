package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.database.app.tables.records.TaskRecord
import io.github.vlsergey.recommend4me.database.app.tables.references.TASK
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Source
import java.time.Duration
import org.jooq.Condition
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(QueuedTasks::class.java)

/**
 * THE QUEUE OF THE COMPUTATIONS IN THE APPLICATION'S DATABASE ([TaskRecords]): a row of every kind of work and of what
 * it is of (`task`), keyed by the three — a work of a source of the content type of the source ([sources]). The plans
 * of the last run of the application are told apart from this one's by their numbers, below [firstPlan]: taken by their
 * owners at the start ([left]), the rest told in the log and let go once every owner took its own ([forget]).
 */
@Component
class QueuedTasks(app: AppDatabase, private val sources: List<Source>) : TaskRecords {
    private val db = app.dsl

    override val firstPlan: Long = System.currentTimeMillis() * PLANS_A_MILLI

    /** The application's settings, the pause of the works kept among them. */
    private val settings = Settings(app)

    /** The row of a work by its key. */
    private val keys = TaskRowKeys(sources)

    /** The plans of the runs of the application before this one. */
    private val leftBehind: Condition = TASK.PLAN_NO.lt(firstPlan)

    override fun planned(planNo: Long, plan: PlannedTask) {
        kept(plan.work)
        db.update(TASK)
            .set(TASK.STATUS, SCHEDULED)
            .set(TASK.PLAN_NO, planNo)
            .set(TASK.DUE, plan.due)
            .set(TASK.PLANNED_SINCE, plan.since)
            .set(TASK.NEXT_ANCHOR, plan.anchor)
            .set(TASK.REASONS, told(plan.reasons))
            .set(TASK.PRIORITY, plan.priority.value)
            .where(keys.of(plan.work))
            .execute()
    }

    override fun reanchor(work: Task<*>, anchor: String?) {
        db.update(TASK).set(TASK.NEXT_ANCHOR, anchor).where(keys.of(work), TASK.PLAN_NO.isNotNull).execute()
    }

    override fun began(work: Task<*>) {
        kept(work)
        db.update(TASK).set(TASK.STATUS, RUNNING).where(keys.of(work)).execute()
    }

    override fun ran(run: FinishedTask) {
        kept(run.work)
        val row = db.selectFrom(TASK).where(keys.of(run.work)).fetchSingle()
        val durations =
            if (run.givenUp) row.durations.orEmpty().toList()
            else (listOf(Duration.between(run.began, run.ended).toMillis()) + row.durations.orEmpty()).take(KEPT_RUNS)
        db.update(TASK)
            .set(TASK.LAST_PLANNED_SINCE, run.plannedSince)
            .set(TASK.LAST_ANCHOR, run.anchor)
            .set(TASK.LAST_BEGAN, run.began)
            .set(TASK.LAST_ENDED, run.ended)
            .set(TASK.LAST_OUTCOME, outcomeOf(run))
            .set(TASK.LAST_WENT_ON, run.wentOn)
            .set(TASK.LAST_REASONS, told(run.reasons))
            .set(TASK.LAST_RESULTS, told(run.results))
            .set(TASK.DURATIONS, durations.toTypedArray<Long?>())
            // A work run of no plan is done; one of a plan is done as its plan ends ([ended])
            .set(TASK.STATUS, if (row.planNo == null) DONE else row.status)
            .where(keys.of(run.work))
            .execute()
    }

    override fun ended(work: Task<*>, planNo: Long) {
        db.update(TASK)
            .set(TASK.STATUS, DONE)
            .setNull(TASK.PLAN_NO)
            .setNull(TASK.DUE)
            .setNull(TASK.PLANNED_SINCE)
            .setNull(TASK.NEXT_ANCHOR)
            .setNull(TASK.REASONS)
            .setNull(TASK.PRIORITY)
            .where(keys.of(work), TASK.PLAN_NO.eq(planNo))
            .execute()
    }

    override fun left(what: TaskKind): List<LeftTask> {
        val rows = db.selectFrom(TASK).where(TASK.WHAT.eq(what.value), leftBehind).fetch()
        if (rows.isEmpty()) return emptyList()
        // Keep the position until the replacement plan is persisted. forget() retires unclaimed rows.
        return rows.map { r ->
            LeftTask(
                workOf(r, what),
                parsed(r.reasons.orEmpty()),
                TaskPriority.entries.firstOrNull { it.value == r.priority } ?: TaskPriority.BACKGROUND,
                r.nextAnchor,
            )
        }
    }

    override fun rows(): List<KeptTask> =
        db.selectFrom(TASK).orderBy(TASK.WHAT, TASK.TYPE_ID, TASK.SOURCE_ID).fetch().mapNotNull { r ->
            val what = kindOf(r.what!!) ?: return@mapNotNull null
            KeptTask(
                workOf(r, what),
                r.typeId,
                r.plannedSince,
                r.nextAnchor,
                finished(r),
                r.durations.orEmpty().filterNotNull(),
            )
        }

    override fun lastRun(work: Task<*>): FinishedTask? =
        db.selectFrom(TASK).where(keys.of(work)).fetchOne()?.let(::finished)

    override var paused: Boolean
        get() = settings.get(PAUSED) == true.toString()
        set(value) = settings.set(PAUSED, value.takeIf { it }?.toString())

    /** Once every owner took its works at the start: those of the last run nobody took, told and let go. */
    @Order(Ordered.LOWEST_PRECEDENCE)
    @EventListener(ApplicationReadyEvent::class)
    fun forget() {
        val rest = db.select(TASK.WHAT, TASK.TYPE_ID, TASK.SOURCE_ID).from(TASK).where(leftBehind).fetch()
        if (rest.isNotEmpty()) {
            log.warn(
                "works the last run left that nobody does again: {}",
                rest.mapTo(ArrayList()) { listOfNotNull(it.value1(), it.value2(), it.value3()).joinToString("/") },
            )
            letGo(leftBehind)
        }
        // A work run of no plan the last run of the application stopped under: not running
        db.update(TASK).set(TASK.STATUS, DONE).where(TASK.STATUS.eq(RUNNING), TASK.PLAN_NO.isNull).execute()
    }

    /** The row of the [work] made, of no plan nor run, unless it is kept. */
    private fun kept(work: Task<*>) {
        val type = keys.typeOf(work)
        db.mergeInto(TASK)
            .using(db.selectOne())
            .on(keys.of(work))
            .whenNotMatchedThenInsert(TASK.WHAT, TASK.SCOPE, TASK.TYPE_ID, TASK.SOURCE_ID, TASK.STATUS)
            .values(work.what.value, TaskRowKeys.scopeOf(work), type, work.source, DONE)
            .execute()
    }

    /** The plans of the rows [of] let go: done, planned no more. */
    private fun letGo(of: Condition) {
        db.update(TASK)
            .set(TASK.STATUS, DONE)
            .setNull(TASK.PLAN_NO)
            .setNull(TASK.DUE)
            .setNull(TASK.PLANNED_SINCE)
            .setNull(TASK.NEXT_ANCHOR)
            .setNull(TASK.REASONS)
            .setNull(TASK.PRIORITY)
            .where(of)
            .execute()
    }

    companion object {
        /** The setting of the pause of the background works, kept while they are paused. */
        private const val PAUSED = "tasks.paused"

        /** The plans of a millisecond a run of the application may make before its numbers reach the next one's. */
        private const val PLANS_A_MILLI = 1000L

        /** The runs whose times a row keeps. */
        private const val KEPT_RUNS = 5

        private const val SCHEDULED = "scheduled"
        private const val RUNNING = "running"
        private const val DONE = "done"
        private const val FAILED = "failed"
        private const val GIVEN_UP = "givenUp"

        /** The last run a row keeps; none of a row never run. */
        private fun finished(r: TaskRecord): FinishedTask? {
            val what = kindOf(r.what!!)
            val began = r.lastBegan
            return if (what == null || began == null) null
            else
                FinishedTask(
                    workOf(r, what),
                    r.lastPlannedSince ?: began,
                    began,
                    r.lastEnded!!,
                    parsed(r.lastReasons.orEmpty()),
                    results(r.lastResults.orEmpty()),
                    failed = r.lastOutcome == FAILED,
                    givenUp = r.lastOutcome == GIVEN_UP,
                    wentOn = r.lastWentOn == true,
                    anchor = r.lastAnchor,
                )
        }

        /** The outcome of a [run] as a row keeps it. */
        private fun outcomeOf(run: FinishedTask): String =
            when {
                run.givenUp -> GIVEN_UP
                run.failed -> FAILED
                else -> DONE
            }

        /** The work of a row, of the kind [what]: a source's named by its source alone, as the code names it. */
        private fun workOf(r: TaskRecord, what: TaskKind): Task<*> =
            Task(QueueKind.of(what), r.typeId.takeIf { r.sourceId == null }, r.sourceId)

        /** The kind of a work kept by its value; none of a kind no longer done. */
        private fun kindOf(value: String): TaskKind? = TaskKind.entries.firstOrNull { it.value == value }

        private fun <V> told(values: Map<String, V>): String =
            values.entries.joinToString(",") { "${it.key}=${it.value}" }

        /** What a run told it made, as a row keeps it: "key=value" by commas. */
        private fun results(text: String): Map<String, Long> =
            text
                .split(',')
                .filter { it.isNotEmpty() }
                .associate { it.substringBefore('=') to (it.substringAfter('=').toLongOrNull() ?: 0) }

        private fun parsed(text: String): Map<String, Int> =
            text
                .split(',')
                .filter { it.isNotEmpty() }
                .associate { it.substringBefore('=') to (it.substringAfter('=').toIntOrNull() ?: 1) }
    }
}
