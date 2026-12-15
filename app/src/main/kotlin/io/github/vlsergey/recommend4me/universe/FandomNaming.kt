package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE NAMING OF THE NORMALIZED FANDOMS BY THEIR DATES, in the user's dictionaries ([db]): of every fandom when its
 * sites' fandoms changed and when its name was last worked out of them ([FandomNormalization]), a fandom waiting
 * between the two (owner, 2026-12-15: "task arguments are not allowed").
 */
class FandomNaming(private val db: DSLContext) {

    /** The sites' fandoms of the fandoms [ids] changed [at]: their names to be worked out again. */
    fun sitesChanged(ids: Collection<Long>, at: Instant) =
        ids.distinct().chunked(CHUNK).forEach { chunk ->
            db.update(FANDOM).set(FANDOM.SITES_CHANGED_AT, at).where(FANDOM.ID.oneOf(chunk)).execute()
        }

    /**
     * The fandoms waiting to have their names worked out — their sites' fandoms changed after they were last named —,
     * the one waiting longest first, [limit] at most.
     */
    fun namingWaits(limit: Int): List<Long> =
        db.select(FANDOM.ID)
            .from(FANDOM)
            .where(FANDOM.NAMING_WAITS.isNotNull)
            .orderBy(FANDOM.NAMING_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! }

    /** The names of the fandoms [ids] worked out of their sites' fandoms as they were [at]. */
    fun named(ids: Collection<Long>, at: Instant) =
        ids.distinct().chunked(CHUNK).forEach { chunk ->
            db.update(FANDOM).set(FANDOM.NAMED_AT, at).where(FANDOM.ID.oneOf(chunk)).execute()
        }

    private companion object {
        /** The ids written by one statement: the length of a query's list, not a meaning. */
        const val CHUNK = 1000
    }
}
