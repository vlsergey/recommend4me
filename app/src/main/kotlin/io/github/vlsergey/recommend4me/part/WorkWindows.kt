package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.database.source.tables.references.PART
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE WINDOWS OF THE CHAPTERS OF ONE WORK, by the encoder of now, as its card and its screen read them — what the tags
 * by its own text are held against: read by the work's key, every part of it, never of another work.
 */
class WorkWindows(private val db: DSLContext, private val store: PartStore) {

    /**
     * The window vectors of the item's parts encoded of their texts of now since [since] — by the encoder of now —:
     * part to its windows, in the parts' order.
     */
    fun byPart(itemId: Long, since: Instant): Map<String, List<FloatArray>> {
        val parts =
            db.select(PART.PART_ID)
                .from(PART)
                .where(PART.ITEM_ID.eq(itemId), PART.ENCODED_AT.ge(since), PART.WINDOWS.gt(0), onSite)
                .orderBy(PART.POSITION)
                .fetch { it.value1()!! }
        val windows = store.windows(itemId.toString(), parts)
        val out = LinkedHashMap<String, List<FloatArray>>()
        parts.forEach { p -> windows[p]?.takeIf { it.isNotEmpty() }?.let { out[p] = it } }
        return out
    }

    /**
     * Whether some part of the item has a text whose windows are not encoded since [since] — by the encoder of now —,
     * or whose pieces are not by the projection [pieces]: a text changed has neither.
     */
    fun pending(itemId: Long, since: Instant, pieces: String): Boolean =
        db.fetchExists(
            PART,
            PART.ITEM_ID.eq(itemId),
            PART.CONTENT_HASH.isNotNull,
            PART.ENCODING_WAITS.isNotNull
                .or(PART.ENCODED_AT.lt(since))
                .or(PART.PIECES.isNull)
                .or(PART.PIECES.ne(pieces)),
            onSite,
        )
}
