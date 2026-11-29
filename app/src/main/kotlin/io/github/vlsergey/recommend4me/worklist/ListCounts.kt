package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_VALUE
import io.github.vlsergey.recommend4me.item.ValueSearch
import org.jooq.Condition
import org.jooq.impl.DSL

/**
 * THE VALUES OF A FILTER FACET COUNTED OF THE INDEX OF THE LIST ([ListIndex]), exactly: every item that has a value —
 * the site's, the model's kept, the user's word on top — counted, no work read, no model run. A page of them chosen in
 * the database — the most items first, then by the key —, its filter, its order and its limit in SQL, the total counted
 * by the same filter: never every value of a facet read to show a page of them.
 */
object ListCounts {

    /**
     * A page of the values of the filter facet [facetId] — of the values [among] alone when given —, [limit] of them
     * from the [offset], each with how many items have it, the most first.
     */
    fun page(
        index: ListIndex,
        facetId: String,
        among: Collection<String>?,
        offset: Int,
        limit: Int,
    ): List<Pair<String, Int>> = index.searching { db ->
        val v = ITEM_VALUE
        val items = DSL.countDistinct(v.ITEM_KEY)
        db.select(v.VALUE_KEY, items)
            .from(v)
            .where(of(facetId, among))
            .groupBy(v.VALUE_KEY)
            .orderBy(items.desc(), v.VALUE_KEY)
            .offset(offset)
            .limit(limit)
            .fetch { it.value1()!! to it.value2()!! }
    }

    /** How many values of the filter facet [facetId] — of the values [among] alone when given — the items have. */
    fun total(index: ListIndex, facetId: String, among: Collection<String>?): Int = index.searching { db ->
        db.select(DSL.countDistinct(ITEM_VALUE.VALUE_KEY))
            .from(ITEM_VALUE)
            .where(of(facetId, among))
            .fetchOne(0, Int::class.java) ?: 0
    }

    /** How many items have each of the values [keys] of the filter facet [facetId]: a key of none left out. */
    fun of(index: ListIndex, facetId: String, keys: Collection<String>): Map<String, Int> =
        if (keys.isEmpty()) emptyMap()
        else
            index.searching { db ->
                val v = ITEM_VALUE
                db.select(v.VALUE_KEY, DSL.countDistinct(v.ITEM_KEY))
                    .from(v)
                    .where(of(facetId, keys))
                    .groupBy(v.VALUE_KEY)
                    .fetch()
                    .associate { it.value1()!! to it.value2()!! }
            }

    /**
     * The values of the filter facet [facetId] that are pairings of any of the characters [pieces], each whole
     * ([ValueSearch.pairingOf]).
     */
    fun keysHolding(index: ListIndex, facetId: String, pieces: Collection<String>): Set<String> =
        if (pieces.isEmpty()) emptySet()
        else
            index.searching { db ->
                val v = ITEM_VALUE
                db.selectDistinct(v.VALUE_KEY)
                    .from(v)
                    .where(v.FACET.eq(facetId), ValueSearch.pairingOf(v.VALUE_KEY, pieces))
                    .fetchSet { it.value1()!! }
            }

    /** How many items of the [sources] have no value of the filter facet [facetId]. */
    fun without(index: ListIndex, facetId: String, sources: Collection<String>): Int = index.searching { db ->
        val v = ITEM_VALUE
        db.selectCount()
            .from(ITEM)
            .where(
                ITEM.SOURCE.`in`(sources),
                ITEM.ITEM_KEY.notIn(DSL.select(v.ITEM_KEY).from(v).where(v.FACET.eq(facetId))),
            )
            .fetchOne(0, Int::class.java) ?: 0
    }

    private fun of(facetId: String, among: Collection<String>?): Condition =
        ITEM_VALUE.FACET.eq(facetId).and(among?.let { ITEM_VALUE.VALUE_KEY.`in`(it) } ?: DSL.noCondition())
}
