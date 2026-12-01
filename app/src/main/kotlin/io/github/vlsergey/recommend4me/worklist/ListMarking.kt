package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_VALUE
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemOrder
import org.jooq.Condition
import org.jooq.impl.DSL

/**
 * THE WORKS OF THE MARKING OF A VALUE, of the index of the list ([ListIndex]) alone (owner, 2026-12-01: "show only
 * those kept in the index"; "give the information of the index, as on the other pages, and the UI loads the rest"): of
 * the sources asked, the items whose facet holds the value — the site's, the model's kept, the user's word on top — or
 * the items the user [said] something of it; a page of them chosen, ordered and counted in the index. No database read,
 * no model run.
 */
object ListMarking {

    /**
     * The items of the sources of [facetIds] — each source's filter id of the facet — whose facet holds the [value] and
     * the user said nothing of; or, [answered], those the user [said] something of: how many in all, and the page of
     * [limit] of them from [offset] in the [order] the list is sorted by.
     */
    fun page(
        index: ListIndex,
        facetIds: Map<String, String>,
        value: String,
        said: Set<ItemKey>,
        answered: Boolean,
        order: ItemOrder,
        offset: Int,
        limit: Int,
    ): Pair<Int, List<ItemKey>> = index.searching { db ->
        val keys = said.map { it.toString() }
        val where =
            if (answered) ITEM.ITEM_KEY.`in`(keys)
            else
                DSL.and(
                    listOf(holding(facetIds, value)) + listOfNotNull(keys.ifEmpty { null }?.let(ITEM.ITEM_KEY::notIn))
                )
        val total = db.selectCount().from(ITEM).where(where).fetchOne(0, Int::class.java) ?: 0
        val page =
            db.select(ITEM.ITEM_KEY)
                .from(ITEM)
                .where(where)
                .orderBy(ListQuery.sort(order, null))
                .limit(limit)
                .offset(offset)
                .fetch { ItemKey.parse(it.value1()!!) }
        total to page
    }

    /** The items of every source of [facetIds] whose facet of the source holds the [value]. */
    private fun holding(facetIds: Map<String, String>, value: String): Condition {
        val v = ITEM_VALUE
        return DSL.or(
            facetIds.map { (source, facetId) ->
                ITEM.SOURCE.eq(source)
                    .and(
                        ITEM.ITEM_KEY.`in`(
                            DSL.select(v.ITEM_KEY).from(v).where(v.FACET.eq(facetId), v.VALUE_KEY.eq(value))
                        )
                    )
            }
        )
    }
}
