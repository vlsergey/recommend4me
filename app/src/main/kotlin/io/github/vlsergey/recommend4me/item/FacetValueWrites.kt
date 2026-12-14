package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_DESCRIPTION
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table

/**
 * Where a reading of a facet's names or descriptions in the order of their writing stands: after the value [key]
 * written [at] — of none, written before the dates were kept (V71), the first of all.
 */
data class ValueChange(val at: Instant?, val key: String)

/**
 * THE SITE'S NAMES AND DESCRIPTIONS OF ITS VALUES IN THE ORDER OF THEIR WRITING, as the source database dates them
 * ([FacetDictionary] writes the date with what it changes): what a reader of the changes takes from where it stands,
 * never every name read to find what changed.
 */
class FacetValueWrites(private val db: DSLContext) {
    /**
     * The names of the facet's values written after [after], in the order of their writing ([ValueChange]), [limit] at
     * most: where each stands, and the name.
     */
    fun namesChangedAfter(facet: String, after: ValueChange?, limit: Int) =
        changedAfter(
            FACET_VALUE,
            FACET_VALUE.FACET.eq(facet),
            FACET_VALUE.CHANGED_AT,
            FACET_VALUE.VALUE_KEY,
            FACET_VALUE.NAME,
            after,
            limit,
        )

    /** What the site says the facet's values mean, written after [after], as [namesChangedAfter] reads the names. */
    fun descriptionsChangedAfter(
        facet: String,
        after: ValueChange?,
        limit: Int,
    ): List<Pair<ValueChange, String>> {
        val d = FACET_VALUE_DESCRIPTION
        return changedAfter(d, d.FACET.eq(facet), d.CHANGED_AT, d.VALUE_KEY, d.DESCRIPTION, after, limit)
    }

    /**
     * The rows of the [table] of a facet ([ofFacet]) written after [after], [limit] at most, each where it stands and
     * its [text]: those of no date first, by their keys, then by their dates and keys — each a range of the index of
     * the facet, the date and the key, never one condition of either H2 walks the facet's every row for.
     */
    @Suppress("LongParameterList")
    private fun changedAfter(
        table: Table<*>,
        ofFacet: Condition,
        at: Field<Instant?>,
        key: Field<String?>,
        text: Field<String?>,
        after: ValueChange?,
        limit: Int,
    ): List<Pair<ValueChange, String>> {
        fun read(where: Condition, count: Int) =
            db.select(at, key, text)
                .from(table)
                .where(ofFacet.and(where))
                .orderBy(at.asc(), key.asc())
                .limit(count)
                .fetch {
                    ValueChange(it.value1(), it.value2()!!) to it.value3()!!
                }
        val since = after?.at
        if (since != null) return read(at.ge(since).and(at.gt(since).or(key.gt(after.key))), limit)
        val undated = read(if (after == null) at.isNull else at.isNull.and(key.gt(after.key)), limit)
        return if (undated.size == limit) undated else undated + read(at.isNotNull, limit - undated.size)
    }
}
