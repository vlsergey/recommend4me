package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import org.jooq.Condition
import org.jooq.DSLContext

/** A matching item in sort order, with its work key and its display rank in that work. */
internal class ListEntry(val key: ItemKey, val work: String, val rank: Int)

/** The first occurrence sets a work's position. Its lowest matching rank supplies the card. */
internal object ListWorks {
    /**
     * The sorted slice already holds every work key. A work with its preferred item on the page needs no other lookup.
     * Only a work missing that item may have a better matching member off the page.
     */
    fun cards(db: DSLContext, items: List<ListEntry>, where: Condition): Map<ItemKey, String> {
        val shown = items.groupBy { it.work }.mapValues { (_, group) -> group.minBy { it.rank } }.toMutableMap()
        val missing = shown.filterValues { it.rank > 0 }.keys
        if (missing.isNotEmpty()) {
            db.select(ITEM.ITEM_KEY, ITEM.WORK, ITEM.WORK_RANK)
                .from(ITEM)
                .where(ITEM.LINKED.isTrue, ITEM.WORK.`in`(missing), where)
                .fetch { r ->
                    val work = r.value2()!!
                    val rank = r.value3()!!
                    if (rank < shown.getValue(work).rank) {
                        shown[work] = ListEntry(ItemKey.parse(r.value1()!!), work, rank)
                    }
                }
        }
        return shown.values.associate { it.key to it.work }
    }
}
