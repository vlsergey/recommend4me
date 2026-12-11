package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.app.tables.references.QUEUED_KEY
import io.github.vlsergey.recommend4me.database.app.tables.references.QUEUED_TASK
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.settings.Settings
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(QueuedTasks::class.java)

/**
 * THE QUEUE OF THE COMPUTATIONS IN THE APPLICATION'S DATABASE ([TaskRecords]): a row of every work not done yet, and of
 * every kind of work its last runs ([TaskRunRepository]). The rows of the last run of the application are told apart
 * from this one's by their plans' numbers, below [firstPlan]: taken by their owners at the start ([left]), the rest
 * told in the log and dropped once every owner took its own ([forget]).
 */
@Component
class QueuedTasks(app: AppDatabase) : TaskRecords, TaskRuns by TaskRunRepository(app.dsl) {
    private val db = app.dsl

    /** The application's settings, the pause of the works kept among them. */
    private val settings = Settings(app)

    override val firstPlan: Long = System.currentTimeMillis() * PLANS_A_MILLI

    override fun planned(
        work: Task<*>,
        planNo: Long,
        due: Instant,
        since: Instant,
        reasons: Map<String, Int>,
        priority: TaskPriority,
        cursor: TaskCursor?,
    ) {
        db.insertInto(QUEUED_TASK)
            .set(QUEUED_TASK.TASK_KEY, key(work))
            .set(QUEUED_TASK.WHAT, work.what.value)
            .set(QUEUED_TASK.TYPE_ID, work.type)
            .set(QUEUED_TASK.SOURCE_ID, work.source)
            .set(QUEUED_TASK.FACET, work.facet)
            .set(QUEUED_TASK.ITEM, work.item)
            .set(QUEUED_TASK.WORKS, work.works?.value)
            .set(QUEUED_TASK.PLAN_NO, planNo)
            .set(QUEUED_TASK.DUE, due)
            .set(QUEUED_TASK.SINCE, since)
            .set(QUEUED_TASK.REASONS, told(reasons))
            .set(QUEUED_TASK.PRIORITY, priority.value)
            .set(QUEUED_TASK.CURSOR_GRADE, cursor?.grade)
            .set(QUEUED_TASK.CURSOR_WORK, cursor?.work)
            .onDuplicateKeyUpdate()
            .set(QUEUED_TASK.PLAN_NO, planNo)
            .set(QUEUED_TASK.DUE, due)
            .set(QUEUED_TASK.SINCE, since)
            .set(QUEUED_TASK.REASONS, told(reasons))
            .set(QUEUED_TASK.PRIORITY, priority.value)
            .set(QUEUED_TASK.CURSOR_GRADE, cursor?.grade)
            .set(QUEUED_TASK.CURSOR_WORK, cursor?.work)
            .execute()
    }

    override fun ended(work: Task<*>, planNo: Long) {
        db.deleteFrom(QUEUED_TASK).where(QUEUED_TASK.TASK_KEY.eq(key(work)), QUEUED_TASK.PLAN_NO.eq(planNo)).execute()
    }

    override fun left(what: TaskKind): List<LeftTask> {
        val rows =
            db.selectFrom(QUEUED_TASK).where(QUEUED_TASK.WHAT.eq(what.value), QUEUED_TASK.PLAN_NO.lt(firstPlan)).fetch()
        if (rows.isEmpty()) return emptyList()
        db.deleteFrom(QUEUED_TASK)
            .where(QUEUED_TASK.TASK_KEY.oneOf(rows.map { it.taskKey }), QUEUED_TASK.PLAN_NO.lt(firstPlan))
            .execute()
        return rows.map { r ->
            LeftTask(
                Task(QueueKind.of(what), r.typeId, r.sourceId, r.facet, r.item, scopeOf(r.works)),
                parsed(r.reasons!!),
                TaskPriority.entries.firstOrNull { it.value == r.priority } ?: TaskPriority.BACKGROUND,
                r.cursorGrade?.let { TaskCursor(it, r.cursorWork) } ?: r.cursorWork?.let { TaskCursor(null, it) },
            )
        }
    }

    override fun want(work: Task<*>, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val taskKey = key(work)
        keys.distinct().chunked(BATCH).forEach { chunk ->
            db.batch(
                    chunk.map { k ->
                        db.mergeInto(QUEUED_KEY)
                            .using(db.selectOne())
                            .on(QUEUED_KEY.TASK_KEY.eq(taskKey), QUEUED_KEY.ITEM_KEY.eq(k))
                            .whenNotMatchedThenInsert(QUEUED_KEY.TASK_KEY, QUEUED_KEY.ITEM_KEY)
                            .values(taskKey, k)
                    }
                )
                .execute()
        }
    }

    override fun wanted(work: Task<*>): List<String> =
        db.select(QUEUED_KEY.ITEM_KEY)
            .from(QUEUED_KEY)
            .where(QUEUED_KEY.TASK_KEY.eq(key(work)))
            .fetch(QUEUED_KEY.ITEM_KEY)
            .filterNotNull()

    override fun done(work: Task<*>, keys: Collection<String>) {
        val taskKey = key(work)
        keys.distinct().chunked(BATCH).forEach { chunk ->
            // By the key asked whole: of the task and a list of items, H2 walks every key of the task
            db.deleteFrom(QUEUED_KEY)
                .where(WholeKeys.of(QUEUED_KEY.TASK_KEY, QUEUED_KEY.ITEM_KEY, taskKey, chunk))
                .execute()
        }
    }

    override var paused: Boolean
        get() = settings.get(PAUSED) == true.toString()
        set(value) = settings.set(PAUSED, value.takeIf { it }?.toString())

    /** Once every owner took its works at the start: those of the last run nobody took, told and dropped. */
    @Order(Ordered.LOWEST_PRECEDENCE)
    @EventListener(ApplicationReadyEvent::class)
    fun forget() {
        val rest =
            db.select(QUEUED_TASK.TASK_KEY)
                .from(QUEUED_TASK)
                .where(QUEUED_TASK.PLAN_NO.lt(firstPlan))
                .fetch(QUEUED_TASK.TASK_KEY)
        if (rest.isNotEmpty()) {
            log.warn("works the last run left that nobody does again: {}", rest.map { it?.replace('\t', '/') })
            db.deleteFrom(QUEUED_TASK).where(QUEUED_TASK.PLAN_NO.lt(firstPlan)).execute()
        }
        // The keys of no work in the queue: of a work nobody does again, or of one that failed and is not planned
        val orphans =
            db.deleteFrom(QUEUED_KEY)
                .whereNotExists(db.selectOne().from(QUEUED_TASK).where(QUEUED_TASK.TASK_KEY.eq(QUEUED_KEY.TASK_KEY)))
                .execute()
        if (orphans > 0) log.info("{} keys of works no longer in the queue dropped", orphans)
    }

    companion object {
        /** The setting of the pause of the background works, kept while they are paused. */
        private const val PAUSED = "tasks.paused"

        /** The keys written or removed by one statement: the length of its list, not a meaning. */
        private const val BATCH = 1000

        /** The plans of a millisecond a run of the application may make before its numbers reach the next one's. */
        private const val PLANS_A_MILLI = 1000L

        /**
         * The key of a [work]: what, type, source, facet and item, tab-separated; and of a task over works, which — as
         * a migration writing a work of the queue keys it too.
         */
        fun key(work: Task<*>): String =
            (listOf(work.what.value, work.type, work.source, work.facet, work.item?.toString()).map { it.orEmpty() } +
                    listOfNotNull(work.works?.value))
                .joinToString("\t")

        /** The kind of a work kept by its value; none of a kind no longer done. */
        internal fun kindOf(value: String): TaskKind? = TaskKind.entries.firstOrNull { it.value == value }

        /** The works a task is of, kept by their value. */
        internal fun scopeOf(value: String?): WorkScope? = WorkScope.entries.firstOrNull { it.value == value }

        internal fun told(reasons: Map<String, Int>): String =
            reasons.entries.joinToString(",") { "${it.key}=${it.value}" }

        internal fun parsed(text: String): Map<String, Int> =
            text
                .split(',')
                .filter { it.isNotEmpty() }
                .associate {
                    it.substringBefore('=') to (it.substringAfter('=').toIntOrNull() ?: 1)
                }
    }
}
