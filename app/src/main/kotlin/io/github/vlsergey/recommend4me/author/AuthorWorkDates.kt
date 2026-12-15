package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_AUTHOR
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/**
 * WHEN THE LISTS OF THE NORMALIZED AUTHORS' WORKS LAST CHANGED (`normalized_author.works_at`), in the dictionaries: a
 * work naming them or not any more, an author bound, merged or taken apart, a work of theirs removed — what their
 * manners are made anew by ([io.github.vlsergey.recommend4me.manner.GroupMannerChanges]), an author waiting since the
 * change after its manner was last made (`manner_at`).
 */
class AuthorWorkDates(private val db: DSLContext) {

    /** The lists of the works of the normalized authors [ids] changed [now]. */
    fun changed(ids: Collection<Long>, now: Instant) = changed(db, ids, now)

    /**
     * The next [limit] normalized authors whose manner waits to be made — their list of works changed after it was last
     * made —, the one waiting longest first: by the index of their waiting.
     */
    fun mannerWaiting(limit: Int): List<Long> =
        db.select(NORMALIZED_AUTHOR.ID)
            .from(NORMALIZED_AUTHOR)
            .where(NORMALIZED_AUTHOR.MANNER_WAITS.isNotNull)
            .orderBy(NORMALIZED_AUTHOR.MANNER_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! }

    /** The manners of the authors [ids] made of their lists of works as they were [at]. */
    fun mannerMade(ids: Collection<Long>, at: Instant) =
        ids.chunked(BATCH).forEach { chunk ->
            db.update(NORMALIZED_AUTHOR)
                .set(NORMALIZED_AUTHOR.MANNER_AT, at)
                .where(NORMALIZED_AUTHOR.ID.oneOf(chunk))
                .execute()
        }

    companion object {
        /** The authors written by one statement: the length of a query's list, not a meaning. */
        private const val BATCH = 1000

        /** The lists of the works of the authors [ids] changed [now], within the transaction [tx]. */
        fun changed(tx: DSLContext, ids: Collection<Long>, now: Instant) =
            ids.distinct().chunked(BATCH).forEach { chunk ->
                tx.update(NORMALIZED_AUTHOR)
                    .set(NORMALIZED_AUTHOR.WORKS_AT, now)
                    .where(NORMALIZED_AUTHOR.ID.oneOf(chunk))
                    .execute()
            }
    }
}
