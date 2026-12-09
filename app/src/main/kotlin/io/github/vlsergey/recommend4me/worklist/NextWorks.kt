package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.task.TaskCursor
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * An item a task over the works takes, its expected grade — none of no expectation —, and of the kinds of data its
 * stage reads, those that changed in the range the sweep does ([StageDue.changed]).
 */
class TakenWork(val key: ItemKey, private val grade: Double, val changed: Set<WorkDatum>) {
    /** Where a task goes on from at this item, it among the next. */
    fun cursor() = TaskCursor(grade, key.toString())
}

/**
 * THE WORKS A TASK OVER THE WORKS TAKES NEXT, of the index of the list (owner, 2026-11-19: "by 1000 books, in the order
 * of the expected grades"; "the works of no prediction at the end"): the items of its [WorkScope] — the user marked
 * their works or not ([ListDocuments.MARKED]) — whose [WorkStage] is to be done ([StageDue]), the highest expected
 * first, of one expectation by their keys, from the cursor on: an item done is no longer to be done, and the next
 * portion is asked from the last one's place.
 */
object NextWorks {
    /** The priority of a task over the works of the [scope]: the marked and rated ahead of the others. */
    fun priority(scope: WorkScope): TaskPriority =
        if (scope == WorkScope.MARKED) TaskPriority.MARKED_WORKS else TaskPriority.OTHER_WORKS

    /**
     * The next [n] items of the [scope] the sweep is to do ([due]), from the [cursor] on, the highest expected first.
     */
    fun next(index: ListIndex, scope: WorkScope, due: StageDue, cursor: TaskCursor, n: Int): List<TakenWork> =
        index.written { db ->
            next(db, scope, due, cursor, n)
        }

    /**
     * How many items of the [scope] the sweep is to do ([due]) from the [cursor] on: what a sweep has left, the total
     * its progress is told by.
     */
    fun left(index: ListIndex, scope: WorkScope, due: StageDue, cursor: TaskCursor): Long = index.written { db ->
        db.fetchCount(due.items, ITEM.MARKED.eq(scope == WorkScope.MARKED), due.condition, after(cursor)).toLong()
    }

    private fun next(db: DSLContext, scope: WorkScope, due: StageDue, cursor: TaskCursor, n: Int): List<TakenWork> {
        val data = due.changed.keys.toList()
        val changed = data.map { DSL.field(due.changed.getValue(it)) }
        return db.select(listOf(ITEM.ITEM_KEY, ITEM.PREDICTION) + changed)
            .from(due.items)
            .where(ITEM.MARKED.eq(scope == WorkScope.MARKED), due.condition, after(cursor))
            .orderBy(ITEM.PREDICTION.desc().nullsLast(), ITEM.ITEM_KEY.asc())
            .limit(n)
            .fetch { r ->
                TakenWork(
                    ItemKey.parse(r[ITEM.ITEM_KEY]!!),
                    r[ITEM.PREDICTION] ?: Double.NEGATIVE_INFINITY,
                    data.filterIndexedTo(HashSet()) { i, _ -> r[changed[i]] == true },
                )
            }
    }

    /**
     * The items after the [cursor] in the order of the tasks: of a lower expectation, or of the same and a greater key
     * — the items of no expectation, of -∞, after every other.
     */
    private fun after(cursor: TaskCursor): Condition {
        val grade = cursor.grade
        val key = ITEM.ITEM_KEY.gt(cursor.work.orEmpty())
        return when (grade) {
            null -> DSL.noCondition()
            Double.NEGATIVE_INFINITY -> ITEM.PREDICTION.isNull.and(key)
            else -> DSL.or(ITEM.PREDICTION.lt(grade), ITEM.PREDICTION.eq(grade).and(key), ITEM.PREDICTION.isNull)
        }
    }
}
