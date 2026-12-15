package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.REMOVED_ITEM
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.Field

/**
 * THE JOURNAL OF THE WORKS REMOVED FROM THE LIBRARY, in the site's file ([ItemRemoval]; owner, 2026-12-15: "removals -
 * through journals"): of every item, when its removal was begun and when the item went, and when its document was taken
 * out of the index of the list and out of the index of the search — each waiting between the two —; its row goes once
 * both are.
 */
class RemovedItems(private val db: DSLContext) {

    /** The removal of the item [id] begun [at]: what a stop cuts short of it is finished by the queue. */
    fun begun(id: Long, at: Instant) {
        db.insertInto(REMOVED_ITEM)
            .set(REMOVED_ITEM.ITEM_ID, id)
            .set(REMOVED_ITEM.REMOVED_AT, at)
            .onDuplicateKeyUpdate()
            .set(REMOVED_ITEM.REMOVED_AT, at)
            .setNull(REMOVED_ITEM.GONE_AT)
            .setNull(REMOVED_ITEM.UNLISTED_AT)
            .setNull(REMOVED_ITEM.UNSEARCHED_AT)
            .execute()
    }

    /** The item [id] went [at], with everything of it: its documents wait to be taken out. */
    fun gone(id: Long, at: Instant) {
        db.update(REMOVED_ITEM).set(REMOVED_ITEM.GONE_AT, at).where(REMOVED_ITEM.ITEM_ID.eq(id)).execute()
    }

    /** The items whose removals a stop cut short. */
    fun removing(): List<Long> =
        db.select(REMOVED_ITEM.ITEM_ID)
            .from(REMOVED_ITEM)
            .where(REMOVED_ITEM.REMOVING_WAITS.isNotNull)
            .orderBy(REMOVED_ITEM.REMOVING_WAITS.asc())
            .fetch { it.value1()!! }

    /** The items gone whose documents of the list wait to be taken out, the one gone longest ago first; [limit]. */
    fun unlisting(limit: Int): List<Long> = waiting(REMOVED_ITEM.UNLISTING_WAITS, limit)

    /** The documents of the list of the items [ids] taken out [at]. */
    fun unlisted(ids: Collection<Long>, at: Instant) = done(REMOVED_ITEM.UNLISTED_AT, ids, at)

    /** The items gone whose documents of the search wait to be taken out, the one gone longest ago first; [limit]. */
    fun unsearching(limit: Int): List<Long> = waiting(REMOVED_ITEM.UNSEARCHING_WAITS, limit)

    /** The documents of the search of the items [ids] taken out [at]. */
    fun unsearched(ids: Collection<Long>, at: Instant) = done(REMOVED_ITEM.UNSEARCHED_AT, ids, at)

    private fun waiting(waits: Field<Instant?>, limit: Int): List<Long> =
        db.select(REMOVED_ITEM.ITEM_ID)
            .from(REMOVED_ITEM)
            .where(waits.isNotNull)
            .orderBy(waits.asc())
            .limit(limit)
            .fetch { it.value1()!! }

    /** The [ids] marked of the [column] [at]; the rows of the items taken out of both indexes go. */
    private fun done(column: Field<Instant?>, ids: Collection<Long>, at: Instant) {
        if (ids.isEmpty()) return
        db.update(REMOVED_ITEM).set(column, at).where(REMOVED_ITEM.ITEM_ID.oneOf(ids)).execute()
        db.deleteFrom(REMOVED_ITEM)
            .where(
                REMOVED_ITEM.ITEM_ID.oneOf(ids),
                REMOVED_ITEM.UNLISTED_AT.isNotNull,
                REMOVED_ITEM.UNSEARCHED_AT.isNotNull,
            )
            .execute()
    }
}
