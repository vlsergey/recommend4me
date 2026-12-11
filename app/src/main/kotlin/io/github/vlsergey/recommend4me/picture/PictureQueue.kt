package io.github.vlsergey.recommend4me.picture

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.PICTURE
import io.github.vlsergey.recommend4me.vector.Vectors
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * The pictures of one source waiting for the picture encoder: those to be worked on next, what the encoder made of
 * them, and the downloads that failed and when each is to be tried again.
 */
class PictureQueue(private val db: DSLContext, private val itemVectors: ItemPictureVectors) {

    /**
     * The pictures of the items [itemIds] to be downloaded: their original not on disk, and without a vector of
     * [encoder] or of an item in [keep]; not failed, or failed and due to be tried again by [dueBy]. In the order of
     * [itemIds], every picture of an item together.
     */
    fun pendingOf(itemIds: List<Long>, encoder: String, keep: Set<Long>, limit: Int, dueBy: Instant): List<Picture> {
        if (itemIds.isEmpty()) return emptyList()
        val out = ArrayList<Picture>()
        itemIds.chunked(PICTURES_BATCH).forEach { chunk ->
            if (out.size >= limit) return@forEach
            val order = chunk.withIndex().associate { (i, id) -> id to i }
            val keepHere = chunk.filter { it in keep }
            out +=
                db.selectFrom(PICTURE)
                    .where(
                        PICTURE.ITEM_ID.oneOf(chunk),
                        due(dueBy),
                        PICTURE.FULL_FILE.isNull,
                    )
                    .and(
                        analyzedBy(encoder)
                            .not()
                            .or(if (keepHere.isEmpty()) DSL.falseCondition() else PICTURE.ITEM_ID.oneOf(keepHere))
                    )
                    .fetch { pictureOf(it, encoder) }
                    .sortedWith(compareBy({ order.getValue(it.itemId) }, { it.position }))
        }
        return out.take(limit)
    }

    /**
     * The items with a picture not analysed by [encoder] yet and not downloaded (not failed, or due to be tried again
     * by [dueBy]).
     */
    fun itemsWithPending(encoder: String, dueBy: Instant): Set<Long> =
        db.selectDistinct(PICTURE.ITEM_ID)
            .from(PICTURE)
            .where(due(dueBy), analyzedBy(encoder).not(), PICTURE.FULL_FILE.isNull)
            .fetchSet { it.value1()!! }

    /**
     * How many pictures wait to be downloaded for the [encoder] by [dueBy], as [itemsWithPending] takes them: counted
     * once as the downloads begin, the total their progress is told by — never for a request.
     */
    fun pendingCount(encoder: String, dueBy: Instant): Long =
        db.fetchCount(PICTURE, due(dueBy), analyzedBy(encoder).not(), PICTURE.FULL_FILE.isNull).toLong()

    /** The pictures of the items [itemIds] downloaded — their original on disk — and not analysed by [encoder] yet. */
    fun downloadedOf(itemIds: Collection<Long>, encoder: String): List<Picture> =
        itemIds.distinct().chunked(PICTURES_BATCH).flatMap { chunk ->
            db.selectFrom(PICTURE)
                .where(
                    PICTURE.ITEM_ID.oneOf(chunk),
                    PICTURE.FULL_FILE.isNotNull,
                    analyzedBy(encoder).not(),
                )
                .orderBy(PICTURE.ITEM_ID, PICTURE.POSITION)
                .fetch { pictureOf(it, encoder) }
        }

    /** The items with a picture downloaded and not analysed by [encoder] yet. */
    fun itemsDownloaded(encoder: String): Set<Long> =
        db.selectDistinct(PICTURE.ITEM_ID)
            .from(PICTURE)
            .where(PICTURE.FULL_FILE.isNotNull, analyzedBy(encoder).not())
            .fetchSet { it.value1()!! }

    /** The picture downloaded: its files on disk, whatever failed before past. */
    fun saveDownloaded(itemId: Long, position: Int, previewFile: String?, fullFile: String) {
        db.update(PICTURE)
            .set(PICTURE.PREVIEW_FILE, previewFile)
            .set(PICTURE.FULL_FILE, fullFile)
            .setNull(PICTURE.ERROR)
            .set(PICTURE.FAILURES, 0)
            .setNull(PICTURE.RETRY_AT)
            .where(PICTURE.ITEM_ID.eq(itemId), PICTURE.POSITION.eq(position))
            .execute()
    }

    /**
     * The picture analysed: its files on disk, its [vector] by [encoder] when it got one — the vectors of its item made
     * again — and whatever failed before past.
     */
    fun saveAnalysis(
        itemId: Long,
        position: Int,
        vector: FloatArray?,
        encoder: String,
        previewFile: String?,
        fullFile: String?,
        now: Instant,
    ) {
        val update = db.update(PICTURE).set(PICTURE.PREVIEW_FILE, previewFile).set(PICTURE.FULL_FILE, fullFile)
        val withVector =
            if (vector != null) {
                update
                    .set(PICTURE.VEC, Vectors.half(vector))
                    .set(PICTURE.ENCODER, encoder)
                    .set(PICTURE.ANALYZED_AT, now)
            } else update
        // Downloaded: whatever failed before is past
        withVector
            .setNull(PICTURE.ERROR)
            .set(PICTURE.FAILURES, 0)
            .setNull(PICTURE.RETRY_AT)
            .where(PICTURE.ITEM_ID.eq(itemId), PICTURE.POSITION.eq(position))
            .execute()
        if (vector != null) itemVectors.refreshItemVectors(listOf(itemId), encoder)
    }

    /**
     * The picture's download failed the [failures]-th time in a row: tried again at [retryAt], never when it is null —
     * a picture that cannot be decoded, or is gone (404).
     */
    fun saveError(itemId: Long, position: Int, error: String, failures: Int, retryAt: Instant?) {
        db.update(PICTURE)
            .set(PICTURE.ERROR, error.take(ERROR_LENGTH))
            .set(PICTURE.FAILURES, failures)
            .set(PICTURE.RETRY_AT, retryAt)
            .where(PICTURE.ITEM_ID.eq(itemId), PICTURE.POSITION.eq(position))
            .execute()
    }

    /** The earliest moment a failed picture is to be tried again; null when none is. */
    fun nextRetry(): Instant? =
        db.select(DSL.min(PICTURE.RETRY_AT)).from(PICTURE).where(PICTURE.ERROR.isNotNull).fetchOne()?.value1()

    private companion object {
        /** The longest error its column holds. */
        const val ERROR_LENGTH = 500

        /** Not failed, or failed and due to be tried again [by]. */
        fun due(by: Instant): Condition = PICTURE.ERROR.isNull.or(PICTURE.RETRY_AT.le(by))
    }
}
