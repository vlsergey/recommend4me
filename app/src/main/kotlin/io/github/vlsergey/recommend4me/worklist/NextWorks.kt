package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * An item a task over the works takes, of the kinds of data its stage reads those that changed since the stage last did
 * it ([StageDue.changed]), whether it did it before the date its source requires ([StageDue.required]: everything of it
 * to be made again), and when it last did it ([done]: none of never).
 */
class TakenWork(val key: ItemKey, val changed: Set<WorkDatum>, val required: Boolean, val done: Long?)

/**
 * THE WORKS A TASK OVER THE WORKS TAKES NEXT, of the index of the list (owner, 2026-11-19: "by 1000 books"): the items
 * of its [WorkScope] — the user marked their works or not ([ListDocuments.MARKED]) — whose [WorkStage] is to be done
 * ([StageDue]), the one its stage did longest ago first — those it never did before every other —, of one date by their
 * keys (owner, 2026-12-14: "every round updates all the works in practically the same order; and above all a restart
 * goes on from the works of the oldest date, not from those done lately"). An item done is marked with when its portion
 * was taken, later than anything that made it due, so it is no longer due, and the next portion is the first of what is
 * left: nothing is kept of where the stage stands but what it did.
 */
object NextWorks {
    /** The priority of a task over the works of the [scope]: the marked and rated ahead of the others. */
    fun priority(scope: WorkScope): TaskPriority =
        if (scope == WorkScope.MARKED) TaskPriority.MARKED_WORKS else TaskPriority.OTHER_WORKS

    /** The next [n] items of the [scope] the stage is to do ([due]), the one its stage did longest ago first. */
    fun next(index: ListIndex, scope: WorkScope, due: StageDue, n: Int): List<TakenWork> = index.written { db ->
        next(db, scope, due, n)
    }

    /** How many items of the [scope] the stage is still to do ([due]): what it has left, its progress told by. */
    fun left(index: ListIndex, scope: WorkScope, due: StageDue): Long = index.written { db ->
        db.fetchCount(due.items, ITEM.MARKED.eq(scope == WorkScope.MARKED), due.condition).toLong()
    }

    private fun next(db: DSLContext, scope: WorkScope, due: StageDue, n: Int): List<TakenWork> {
        val data = due.changed.keys.toList()
        val changed = data.map { DSL.field(due.changed.getValue(it)) }
        val required = DSL.field(due.required)
        return db.select(listOf(ITEM.ITEM_KEY, due.done, required) + changed)
            .from(due.items)
            .where(ITEM.MARKED.eq(scope == WorkScope.MARKED), due.condition)
            .orderBy(due.done.asc().nullsFirst(), ITEM.ITEM_KEY.asc())
            .limit(n)
            .fetch { r ->
                TakenWork(
                    ItemKey.parse(r[ITEM.ITEM_KEY]!!),
                    data.filterIndexedTo(HashSet()) { i, _ -> r[changed[i]] == true },
                    r[required] == true,
                    r[due.done],
                )
            }
    }
}
