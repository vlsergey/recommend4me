package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM_FACET
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType

/**
 * WHAT THE SITE SAYS OF ITS ITEMS, MEASURED — the characters of their texts, the number of their values, whether they
 * have a value — counted by the source database, nothing of the texts or the values read: which of the items of a work
 * it is shown with ([io.github.vlsergey.recommend4me.work.Works]).
 */
interface ItemMeasures {
    /** The characters of all the texts of each of the items [ids]: item to characters. */
    fun lengthsOf(ids: Collection<Long>): Map<Long, Long>

    /** How many values of every facet together the site gives each of the items [ids]: item to values. */
    fun valueCountsOf(ids: Collection<Long>): Map<Long, Int>

    /**
     * Those of the items [ids] the site gives any of the [keys] of the [facet]: of a facet of one value, the value a
     * work is shown by first ([io.github.vlsergey.recommend4me.contenttype.StandardValue.shownFirst], a finished book).
     */
    fun withAnyOf(ids: Collection<Long>, facet: String, keys: Collection<String>): Set<Long>
}

/**
 * The [ItemMeasures] of the source database [db], whose works have the texts of the keys [texts] ([SiteTexts]) and the
 * facets of one value of the [columns] of their rows.
 */
internal class ItemMeasureRepository(
    private val db: DSLContext,
    texts: Collection<String>,
    private val columns: ItemFacetColumns,
) : ItemMeasures {

    /** The length of all the texts of an item's row together. */
    private val length =
        texts
            .map { DSL.coalesce(DSL.charLength(DSL.field(DSL.name(SiteTexts.columnOf(it)), SQLDataType.VARCHAR)), 0) }
            .reduceOrNull { a, b -> a.plus(b) }

    override fun lengthsOf(ids: Collection<Long>): Map<Long, Long> {
        val sum = length ?: return emptyMap()
        return ids.distinct()
            .chunked(ITEM_BATCH)
            .flatMap { chunk ->
                db.select(ITEM.INTERNAL_ID, sum).from(ITEM).where(ITEM.INTERNAL_ID.oneOf(chunk)).and(sum.gt(0)).fetch {
                    it.value1()!! to (it.value2()?.toLong() ?: 0L)
                }
            }
            .toMap()
    }

    override fun valueCountsOf(ids: Collection<Long>): Map<Long, Int> {
        val rows =
            ids.distinct()
                .chunked(ITEM_BATCH)
                .flatMap { chunk ->
                    db.select(ITEM_FACET.ITEM_ID, DSL.count())
                        .from(ITEM_FACET)
                        .where(ITEM_FACET.ITEM_ID.oneOf(chunk))
                        .groupBy(ITEM_FACET.ITEM_ID)
                        .fetch { it.value1()!! to it.value2()!! }
                }
                .toMap()
        // The values of the facets of one value, in the items' rows, counted with the rest
        val ofColumns = columns.facetsOf(ids).mapValues { it.value.size }
        return (rows.keys + ofColumns.keys).associateWith { id -> (rows[id] ?: 0) + (ofColumns[id] ?: 0) }
    }

    override fun withAnyOf(ids: Collection<Long>, facet: String, keys: Collection<String>): Set<Long> =
        if (keys.isEmpty()) emptySet() else columns.withAnyOf(ids, facet, keys)
}
