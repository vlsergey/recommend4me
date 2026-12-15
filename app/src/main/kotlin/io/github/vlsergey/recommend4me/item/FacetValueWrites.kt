package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_DESCRIPTION
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table

/**
 * THE SITE'S NAMES AND DESCRIPTIONS OF ITS VALUES WAITING TO BE ENCODED (owner, 2026-12-15: "there must be no tasks of
 * several anchors; make it dates by the model of the data too"): a value's name and its description keep when they were
 * encoded (`facet_value.name_encoded_at`, `facet_value_description.encoded_at`), and wait since their change after it
 * ([FacetDictionary] dates what it changes) — those of no date, written before the dates were kept (V71), as of the
 * first of all.
 */
class FacetValueWrites(private val db: DSLContext) {
    /**
     * The names of the facet's values waiting to be encoded, the one waiting longest first, [limit] at most: by key.
     */
    fun namesWaiting(facet: String, limit: Int): Map<String, String> =
        waiting(FACET_VALUE, FACET_VALUE.FACET.eq(facet), FACET_VALUE.NAME_ENCODING_WAITS, FACET_VALUE.NAME, limit)

    /** The descriptions of the facet's values waiting to be encoded, as [namesWaiting] reads the names. */
    fun descriptionsWaiting(facet: String, limit: Int): Map<String, String> {
        val d = FACET_VALUE_DESCRIPTION
        return waiting(d, d.FACET.eq(facet), d.ENCODING_WAITS, d.DESCRIPTION, limit)
    }

    /** The names of the facet's values [keys] encoded as they were [at]. */
    fun namesEncoded(facet: String, keys: Collection<String>, at: Instant) =
        keys.chunked(BATCH).forEach { chunk ->
            db.update(FACET_VALUE)
                .set(FACET_VALUE.NAME_ENCODED_AT, at)
                .where(FACET_VALUE.FACET.eq(facet), FACET_VALUE.VALUE_KEY.oneOf(chunk))
                .execute()
        }

    /** The descriptions of the facet's values [keys] encoded as they were [at]. */
    fun descriptionsEncoded(facet: String, keys: Collection<String>, at: Instant) =
        keys.chunked(BATCH).forEach { chunk ->
            db.update(FACET_VALUE_DESCRIPTION)
                .set(FACET_VALUE_DESCRIPTION.ENCODED_AT, at)
                .where(FACET_VALUE_DESCRIPTION.FACET.eq(facet), FACET_VALUE_DESCRIPTION.VALUE_KEY.oneOf(chunk))
                .execute()
        }

    /** Every name and description of the facet to be encoded anew, as never encoded: of another encoder. */
    fun encodedAnew(facet: String) {
        db.update(FACET_VALUE)
            .setNull(FACET_VALUE.NAME_ENCODED_AT)
            .where(FACET_VALUE.FACET.eq(facet), FACET_VALUE.NAME_ENCODED_AT.isNotNull)
            .execute()
        db.update(FACET_VALUE_DESCRIPTION)
            .setNull(FACET_VALUE_DESCRIPTION.ENCODED_AT)
            .where(FACET_VALUE_DESCRIPTION.FACET.eq(facet), FACET_VALUE_DESCRIPTION.ENCODED_AT.isNotNull)
            .execute()
    }

    /**
     * The rows of the [table] of a facet ([ofFacet]) whose [waits] is set, the one waiting longest first, [limit] at
     * most: their keys and their [text] — a range of the index of the facet and the waiting.
     */
    private fun waiting(
        table: Table<*>,
        ofFacet: Condition,
        waits: Field<Instant?>,
        text: Field<String?>,
        limit: Int,
    ): Map<String, String> {
        val key = table.field("VALUE_KEY", String::class.java)!!
        return db.select(key, text)
            .from(table)
            .where(ofFacet, waits.isNotNull)
            .orderBy(waits.asc())
            .limit(limit)
            .fetchMap({ it.value1()!! }, { it.value2()!! })
    }

    private companion object {
        /** The keys written by one statement: the length of a query's list, not a meaning. */
        const val BATCH = 1000
    }
}
