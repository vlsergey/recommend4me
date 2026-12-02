package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.database.source.tables.references.PART
import org.jooq.DSLContext

/**
 * THE WINDOWS OF THE CHAPTERS OF ONE WORK, by an encoder, as its card and its screen read them — what a work's expected
 * grade is explained by, what the tags by its own text are held against: read by the work's key, a part or every part
 * of it, never of another work.
 */
class WorkWindows(private val db: DSLContext, private val store: PartStore) {

    /** The window vectors by [encoder] of the item's parts: part to its windows, in the parts' order. */
    fun byPart(itemId: Long, encoder: String): Map<String, List<FloatArray>> {
        val parts =
            db.select(PART.PART_ID)
                .from(PART)
                .where(PART.ITEM_ID.eq(itemId), PART.ENCODER.eq(encoder), PART.WINDOWS.gt(0), onSite)
                .orderBy(PART.POSITION)
                .fetch { it.value1()!! }
        val windows = store.windows(itemId.toString(), parts)
        val out = LinkedHashMap<String, List<FloatArray>>()
        parts.forEach { p -> windows[p]?.takeIf { it.isNotEmpty() }?.let { out[p] = it } }
        return out
    }

    /** The window vectors by [encoder] of the part [partId] of the item, in order; null when it has none by it. */
    fun ofPart(itemId: Long, partId: String, encoder: String): List<FloatArray>? {
        val encoded =
            db.fetchExists(
                PART,
                PART.ITEM_ID.eq(itemId),
                PART.PART_ID.eq(partId),
                PART.ENCODER.eq(encoder),
                PART.WINDOWS.gt(0),
                onSite,
            )
        return if (encoded) store.windows(itemId.toString(), listOf(partId))[partId] else null
    }

    /**
     * Whether some part of the item has a text whose windows are not encoded by [encoder] yet, or whose pieces are not
     * by the projection [pieces]: a text changed has neither.
     */
    fun pending(itemId: Long, encoder: String, pieces: String): Boolean =
        db.fetchExists(
            PART,
            PART.ITEM_ID.eq(itemId),
            PART.CONTENT_HASH.isNotNull,
            PART.ENCODER.isNull.or(PART.ENCODER.ne(encoder)).or(PART.PIECES.isNull).or(PART.PIECES.ne(pieces)),
            onSite,
        )
}
