package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_VALUE
import io.github.vlsergey.recommend4me.item.ItemKey
import org.jooq.DSLContext

/**
 * THE VALUES OF THE ITEMS AS THE LIST KEEPS THEM ([ListDocuments]): of every filter facet, the site's, the model's kept
 * and the user's word on top — what the filters pass a work by, and the cards of a page show (user, 2026-11-17: no
 * model run for a card). Read of the rows of the items alone, by their keys, or of every item of a source in one pass.
 */
object ListFacetValues {

    /** Just the first value of one filter per source. The stored position is zero based. */
    internal fun firstOf(
        index: ListIndex,
        keys: Collection<ItemKey>,
        filters: Map<String, String>,
    ): Map<ItemKey, String> {
        val asked = keys.filter { it.source in filters }
        if (asked.isEmpty()) return emptyMap()
        val v = ITEM_VALUE
        val out = HashMap<ItemKey, String>()
        index.searching { db ->
            ListAmong.of(db, asked.map { it.toString() }) {
                db.select(v.ITEM_KEY, v.FACET, v.VALUE_KEY)
                    .from(v)
                    .where(ListAmong.keyIn(v.ITEM_KEY), v.FACET.`in`(filters.values.distinct()), v.POS.eq(0))
                    .fetch { r ->
                        val item = ItemKey.parse(r.value1()!!)
                        if (filters[item.source] == r.value2()) out[item] = r.value3()!!
                    }
            }
        }
        return out
    }

    /** Of the items [keys], every filter facet's values by its filter id, in their order; an item of no row none. */
    fun of(index: ListIndex, keys: Collection<ItemKey>): Map<ItemKey, Map<String, List<String>>> {
        if (keys.isEmpty()) return emptyMap()
        val out = HashMap<ItemKey, LinkedHashMap<String, MutableList<String>>>()
        val v = ITEM_VALUE
        index.searching { db ->
            ListAmong.of(db, keys.map { it.toString() }) {
                db.select(v.ITEM_KEY, v.FACET, v.VALUE_KEY)
                    .from(v)
                    .where(ListAmong.keyIn(v.ITEM_KEY))
                    .orderBy(v.ITEM_KEY, v.FACET, v.POS)
                    .fetch { r ->
                        out.getOrPut(ItemKey.parse(r.value1()!!)) { LinkedHashMap() }
                            .getOrPut(r.value2()!!) { ArrayList() } += r.value3()!!
                    }
            }
        }
        return out
    }

    /** Every value of the filter facet [facetId] some item has. */
    fun valuesOf(db: DSLContext, facetId: String): List<String> =
        db.selectDistinct(ITEM_VALUE.VALUE_KEY).from(ITEM_VALUE).where(ITEM_VALUE.FACET.eq(facetId)).fetch {
            it.value1()!!
        }

    /**
     * Of every item of the [source] the index holds, its values of the filter facets [facetIds] by their numbers — a
     * value one number whichever item has it, its name in [ItemRows.names] —, the keys of its values of the facets read
     * [apart] ([ItemRows.apart]), its numbers of [numberIds], and when [predicted] its prediction and chance of
     * interest: what a computation over every work reads of the index, in one pass of each table, no database read and
     * no value a string an item (user, 2026-11-18).
     */
    fun everyItem(
        index: ListIndex,
        source: String,
        facetIds: Collection<String>,
        numberIds: Collection<String>,
        titles: Boolean = false,
        apart: Collection<String> = emptyList(),
        predicted: Boolean = false,
    ): ItemRows = everyItemOf(index, listOf(source), facetIds, numberIds, titles, apart, predicted).getValue(source)

    /**
     * Of every item of the [sources], as [everyItem] reads them of one, in one pass of each table for them all — a pass
     * walks the whole table whatever the source's size: of every source its items' rows.
     */
    fun everyItemOf(
        index: ListIndex,
        sources: List<String>,
        facetIds: Collection<String>,
        numberIds: Collection<String>,
        titles: Boolean = false,
        apart: Collection<String> = emptyList(),
        predicted: Boolean = false,
    ): Map<String, ItemRows> = index.searching { db ->
        EveryItem(sources, facetIds.toList(), numberIds.toList(), titles, apart.toList(), predicted).read(db)
    }
}
