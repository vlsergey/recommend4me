package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkClusters
import org.jooq.Condition
import org.jooq.DSLContext

/**
 * Resolve only the linked works touched by the sorted slice. Its first occurrence sets a work's position. Even an item
 * outside the slice can be its card if it passes the filters and ranks first for display. The full membership gives the
 * card the same work key on every page, including when a source is hidden.
 */
internal class ListWorks(db: DSLContext, keys: List<ItemKey>, where: Condition, relevance: Map<ItemKey, Int>?) {
    val cards: List<ItemKey>
    val clusters: WorkClusters

    init {
        val groups = if (keys.isEmpty()) emptyList() else members(db, keys, where)
        clusters = WorkClusters.of(groups.map { group -> group.map { it.key } })
        val shown = HashMap<ItemKey, ItemKey>()
        for (group in groups) {
            val eligible = group.filter { it.matches }
            val card =
                if (relevance == null) eligible.first() else eligible.minBy { relevance[it.key] ?: Int.MAX_VALUE }
            group.forEach { shown[it.key] = card.key }
        }
        cards = keys.map { shown[it] ?: it }.distinct()
    }

    private class Member(val key: ItemKey, val matches: Boolean)

    /** Read the page's groups in display order. Test the filters without dropping the other members. */
    private fun members(db: DSLContext, keys: List<ItemKey>, where: Condition): Collection<List<Member>> {
        val works =
            db.select(ITEM.WORK)
                .from(ITEM)
                .where(ITEM.ITEM_KEY.`in`(keys.map { it.toString() }), ITEM.LINKED.isTrue)
                .fetchSet(ITEM.WORK)
        if (works.isEmpty()) return emptyList()
        return db.select(ITEM.WORK, ITEM.ITEM_KEY, where)
            .from(ITEM)
            .where(ITEM.WORK.`in`(works))
            .orderBy(ITEM.WORK_RANK)
            .fetchGroups({ it.value1()!! }, { Member(ItemKey.parse(it.value2()!!), it.value3() == true) })
            .values
    }
}
