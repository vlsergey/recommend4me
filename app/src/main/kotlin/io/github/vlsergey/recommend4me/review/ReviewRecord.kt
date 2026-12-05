package io.github.vlsergey.recommend4me.review

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.time.Instant

/**
 * A review as the store keeps it ([ReviewStore.REVIEW]): its author, its stars and its date, each told whether there is
 * one, then its text as it is, UTF-8 — the store compresses it.
 */
internal object ReviewRecord {

    fun bytesOf(author: String?, stars: Double?, postedAt: Instant?, content: String): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            d.writeBoolean(author != null)
            author?.let(d::writeUTF)
            d.writeBoolean(stars != null)
            stars?.let(d::writeDouble)
            d.writeBoolean(postedAt != null)
            postedAt?.let {
                d.writeLong(it.epochSecond)
                d.writeInt(it.nano)
            }
            d.write(content.toByteArray(Charsets.UTF_8))
        }
        return out.toByteArray()
    }

    /** The review [reviewId] of the item [itemId] of its bytes. */
    fun of(itemId: Long, reviewId: String, bytes: ByteArray): StoredReview =
        DataInputStream(ByteArrayInputStream(bytes)).use { d ->
            val author = if (d.readBoolean()) d.readUTF() else null
            val stars = if (d.readBoolean()) d.readDouble() else null
            val postedAt = if (d.readBoolean()) Instant.ofEpochSecond(d.readLong(), d.readInt().toLong()) else null
            StoredReview(itemId, reviewId, author, stars, String(d.readAllBytes(), Charsets.UTF_8), postedAt)
        }
}
