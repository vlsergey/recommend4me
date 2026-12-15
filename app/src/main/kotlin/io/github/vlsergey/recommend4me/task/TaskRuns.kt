package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.database.app.tables.records.TaskRunRecord
import io.github.vlsergey.recommend4me.database.app.tables.references.TASK_RUN
import io.github.vlsergey.recommend4me.task.QueuedTasks.Companion.key
import io.github.vlsergey.recommend4me.task.QueuedTasks.Companion.kindOf
import io.github.vlsergey.recommend4me.task.QueuedTasks.Companion.parsed
import io.github.vlsergey.recommend4me.task.QueuedTasks.Companion.told
import java.time.Duration
import org.jooq.DSLContext

/**
 * THE LAST RUNS OF THE WORKS OF THE QUEUE: what ran of every kind, when and why, failed or given up — what the page of
 * the models lists, what a work asked of is told by when it is done, and what a work to come is expected to take.
 */
interface TaskRuns {
    /** A run of a work ended, kept among the last of its kind. */
    fun ran(run: FinishedTask)

    /** The last runs, the oldest first. */
    fun runs(): List<FinishedTask>

    /** The last run of the [work], read by its own keys; none of a work never run, or of a kind no longer done. */
    fun lastRun(work: Task<*>): FinishedTask?

    /**
     * Of every kind of work, its last run for every content type and site it ran for — of any facet or item of them —:
     * what the graph of the kinds tells of each; a kind never run, or no longer done, of none.
     */
    fun lastOfEach(): List<FinishedTask>

    /** How long a work of the [work]'s kind is expected to take: the mean of its last runs not given up; or none. */
    fun expected(work: Task<*>): Long?
}

/** The [TaskRuns] kept in the application's database [db], of every kind of work its last [KEPT_RUNS]. */
internal class TaskRunRepository(private val db: DSLContext) : TaskRuns {
    override fun ran(run: FinishedTask) {
        val kind = key(run.work.copy(item = null))
        db.insertInto(TASK_RUN)
            .set(TASK_RUN.KIND_KEY, kind)
            .set(TASK_RUN.WHAT, run.work.what.value)
            .set(TASK_RUN.TYPE_ID, run.work.type)
            .set(TASK_RUN.SOURCE_ID, run.work.source)
            .set(TASK_RUN.FACET, run.work.facet)
            .set(TASK_RUN.ITEM, run.work.item)
            .set(TASK_RUN.BEGAN, run.began)
            .set(TASK_RUN.ENDED, run.ended)
            .set(TASK_RUN.REASONS, told(run.reasons))
            .set(TASK_RUN.FAILED, run.failed)
            .set(TASK_RUN.GIVEN_UP, run.givenUp)
            .set(TASK_RUN.WENT_ON, run.wentOn)
            .execute()
        // Of the kind, its last runs alone
        val kept =
            db.select(TASK_RUN.ID)
                .from(TASK_RUN)
                .where(TASK_RUN.KIND_KEY.eq(kind))
                .orderBy(TASK_RUN.ENDED.desc(), TASK_RUN.ID.desc())
                .limit(KEPT_RUNS)
                .fetch(TASK_RUN.ID)
        db.deleteFrom(TASK_RUN).where(TASK_RUN.KIND_KEY.eq(kind), TASK_RUN.ID.notIn(kept)).execute()
    }

    override fun runs(): List<FinishedTask> =
        db.selectFrom(TASK_RUN)
            .orderBy(TASK_RUN.ENDED.desc(), TASK_RUN.ID.desc())
            .limit(TOLD_RUNS)
            .fetch()
            .mapNotNull(::finished)
            .reversed()

    override fun lastRun(work: Task<*>): FinishedTask? =
        db.selectFrom(TASK_RUN)
            .where(TASK_RUN.KIND_KEY.eq(key(work.copy(item = null))), TASK_RUN.ITEM.isNotDistinctFrom(work.item))
            .orderBy(TASK_RUN.ENDED.desc(), TASK_RUN.ID.desc())
            .limit(1)
            .fetchOne()
            ?.let(::finished)

    override fun lastOfEach(): List<FinishedTask> {
        // Of a kind, a type and a site, the run no other of them ended after: the table holds the last runs alone
        val newer = TASK_RUN.`as`("newer")
        val later = newer.ENDED.gt(TASK_RUN.ENDED).or(newer.ENDED.eq(TASK_RUN.ENDED).and(newer.ID.gt(TASK_RUN.ID)))
        val same =
            newer.WHAT.eq(TASK_RUN.WHAT)
                .and(newer.TYPE_ID.isNotDistinctFrom(TASK_RUN.TYPE_ID))
                .and(newer.SOURCE_ID.isNotDistinctFrom(TASK_RUN.SOURCE_ID))
        return db.selectFrom(TASK_RUN)
            .whereNotExists(db.selectOne().from(newer).where(same, later))
            .orderBy(TASK_RUN.WHAT, TASK_RUN.TYPE_ID, TASK_RUN.SOURCE_ID)
            .fetch()
            .mapNotNull(::finished)
    }

    override fun expected(work: Task<*>): Long? {
        val last =
            db.select(TASK_RUN.BEGAN, TASK_RUN.ENDED)
                .from(TASK_RUN)
                .where(TASK_RUN.KIND_KEY.eq(key(work.copy(item = null))), TASK_RUN.GIVEN_UP.isFalse)
                .orderBy(TASK_RUN.ENDED.desc(), TASK_RUN.ID.desc())
                .limit(MEAN_OF)
                .fetch()
        if (last.isEmpty()) return null
        return last.sumOf { Duration.between(it.value1()!!, it.value2()!!).toMillis() } / last.size
    }

    /** A run as it was kept; none of a kind no longer done, which is not told. */
    private fun finished(r: TaskRunRecord): FinishedTask? {
        val what = kindOf(r.what!!) ?: return null
        return FinishedTask(
            Task(QueueKind.of(what), r.typeId, r.sourceId, r.facet, r.item),
            r.began!!,
            r.ended!!,
            parsed(r.reasons!!),
            r.failed!!,
            r.givenUp!!,
            r.wentOn!!,
        )
    }

    private companion object {
        /** The runs kept of every kind of work, and those whose mean a work to come is expected to take. */
        const val KEPT_RUNS = 5
        const val MEAN_OF = 3

        /** The last runs the interface is told of. */
        const val TOLD_RUNS = 5
    }
}
