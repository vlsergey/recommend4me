package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * An item a task over the works takes, of the kinds of data its stage reads those that changed since the stage last did
 * it ([StageDue.changed]), and when it last did it ([done]: none of never).
 */
class TakenWork(val key: ItemKey, val changed: Set<WorkDatum>, val done: Instant?)

/**
 * THE WORKS A TASK OVER THE WORKS TAKES NEXT, of the index of the list (owner, 2026-11-19: "by 1000 books"): the items
 * whose [WorkStage] is to be done ([StageDue]), the one its stage did longest ago first — those it never did before
 * every other —, of one date by their keys (owner, 2026-12-14: "every round updates all the works in practically the
 * same order; and above all a restart goes on from the works of the oldest date, not from those done lately"), the
 * works the user marked or rated not told apart from the others (owner, 2026-12-15). An item done is marked with when
 * its portion was taken, later than anything that made it due, so it is no longer due, and the next portion is the
 * first of what is left: nothing is kept of where the stage stands but what it did.
 */
object NextWorks {
    /** The next [n] items the stage is to do ([due]), the one its stage did longest ago first. */
    fun next(index: ListIndex, due: StageDue, n: Int): List<TakenWork> = index.written { db -> next(db, due, n) }

    /** How many items the stage is still to do ([due]): what it has left, its progress told by. */
    fun left(index: ListIndex, due: StageDue): Long = index.written { db ->
        db.fetchCount(due.items, due.condition).toLong()
    }

    /** Whether the stage is still to do ([due]) an item the user marked or rated ([ListDocuments.MARKED]). */
    fun anyMarked(index: ListIndex, due: StageDue): Boolean = index.written { db ->
        db.fetchExists(due.items, ITEM.MARKED.eq(true), due.condition)
    }

    /** Whether any of the documents just written still has a computation outstanding. */
    fun anyAmong(index: ListIndex, due: StageDue, keys: Collection<ItemKey>): Boolean = index.written { db ->
        ListAmong.of(db, keys.map { it.toString() }) { db.fetchExists(due.items, ListIndex.AMONG, due.condition) }
    }

    private fun next(db: DSLContext, due: StageDue, n: Int): List<TakenWork> {
        val data = due.changed.keys.toList()
        val changed = data.map { DSL.field(due.changed.getValue(it)) }
        return db.select(listOf(ITEM.ITEM_KEY, due.done) + changed)
            .from(due.items)
            .where(due.condition)
            .orderBy(due.done.asc().nullsFirst(), ITEM.ITEM_KEY.asc())
            .limit(n)
            .fetch { r ->
                TakenWork(
                    ItemKey.parse(r[ITEM.ITEM_KEY]!!),
                    data.filterIndexedTo(HashSet()) { i, _ -> r[changed[i]] == true },
                    r[due.done],
                )
            }
    }
}
