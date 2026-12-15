package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_PARENT
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_SYNONYM
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * WHAT A SITE SAID OF ITS VALUES BETWEEN THEM WAITING TO RELATE THEM (owner, 2026-12-15: "task arguments are not
 * allowed"): a synonym of a value and a value under another keep when they were told anew and when the values were
 * related by them ([FacetValueRelations] dates what it writes anew), and wait between the two.
 */
class FacetRelationsTold(private val db: DSLContext) {

    /** The synonyms of the facet's values waiting, the one waiting longest first, [limit] at most: synonym to value. */
    fun synonymsWaiting(facet: String, limit: Int): List<Pair<String, String>> =
        db.select(FACET_VALUE_SYNONYM.SYNONYM_KEY, FACET_VALUE_SYNONYM.VALUE_KEY)
            .from(FACET_VALUE_SYNONYM)
            .where(FACET_VALUE_SYNONYM.FACET.eq(facet), FACET_VALUE_SYNONYM.RELATING_WAITS.isNotNull)
            .orderBy(FACET_VALUE_SYNONYM.RELATING_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! to it.value2()!! }

    /**
     * The values of the facet under others waiting, as [synonymsWaiting] reads the synonyms: value to the one above.
     */
    fun parentsWaiting(facet: String, limit: Int): List<Pair<String, String>> =
        db.select(FACET_VALUE_PARENT.VALUE_KEY, FACET_VALUE_PARENT.PARENT_KEY)
            .from(FACET_VALUE_PARENT)
            .where(FACET_VALUE_PARENT.FACET.eq(facet), FACET_VALUE_PARENT.RELATING_WAITS.isNotNull)
            .orderBy(FACET_VALUE_PARENT.RELATING_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! to it.value2()!! }

    /** The values related by the facet's [synonyms] — synonym to value — as they were told [at]. */
    fun synonymsRelated(facet: String, synonyms: Collection<Pair<String, String>>, at: Instant) =
        synonyms.chunked(BATCH).forEach { chunk ->
            db.update(FACET_VALUE_SYNONYM)
                .set(FACET_VALUE_SYNONYM.RELATED_AT, at)
                .where(
                    WholeKeys.of(
                        FACET_VALUE_SYNONYM.FACET,
                        FACET_VALUE_SYNONYM.SYNONYM_KEY,
                        facet,
                        chunk.map { it.first },
                    )
                )
                .execute()
        }

    /** The values related by the facet's [parents] — value to the one above — as they were told [at]. */
    fun parentsRelated(facet: String, parents: Collection<Pair<String, String>>, at: Instant) =
        parents.chunked(BATCH).forEach { chunk ->
            db.update(FACET_VALUE_PARENT)
                .set(FACET_VALUE_PARENT.RELATED_AT, at)
                .where(
                    DSL.row(FACET_VALUE_PARENT.FACET, FACET_VALUE_PARENT.VALUE_KEY, FACET_VALUE_PARENT.PARENT_KEY)
                        .`in`(
                            chunk.map { (key, parent) ->
                                DSL.row(
                                    DSL.inline(facet, FACET_VALUE_PARENT.FACET),
                                    DSL.inline(key, FACET_VALUE_PARENT.VALUE_KEY),
                                    DSL.inline(parent, FACET_VALUE_PARENT.PARENT_KEY),
                                )
                            }
                        )
                )
                .execute()
        }

    /**
     * The values of the facet above and under the values [keys] told again [at]: those values bound anew, the values to
     * be related by them as if told now.
     */
    fun parentsToldAgain(facet: String, keys: Collection<String>, at: Instant) =
        keys.distinct().chunked(BATCH).forEach { chunk ->
            val p = FACET_VALUE_PARENT
            db.update(p).set(p.TOLD_AT, at).where(WholeKeys.of(p.FACET, p.VALUE_KEY, facet, chunk)).execute()
            db.update(p).set(p.TOLD_AT, at).where(WholeKeys.of(p.FACET, p.PARENT_KEY, facet, chunk)).execute()
        }

    private companion object {
        /** The keys written by one statement: the length of a query's list, not a meaning. */
        const val BATCH = 1000
    }
}
