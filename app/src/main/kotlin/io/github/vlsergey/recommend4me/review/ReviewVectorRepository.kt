package io.github.vlsergey.recommend4me.review

import io.github.vlsergey.recommend4me.textvector.VectorsByEncoder
import io.github.vlsergey.recommend4me.vector.ByteVectors
import java.nio.ByteBuffer
import kotlin.concurrent.withLock
import org.rocksdb.WriteBatch

/** A review's vector to keep: of its item and id, made of the text of the key [textKey]. */
class EncodedReview(val itemId: Long, val reviewId: String, val textKey: Long, val vector: FloatArray)

/**
 * The vectors of the reviews of one source, every review's own, in its store of reviews ([ReviewStore.VECTOR]) by the
 * encoder, the item and the review: a vector told by the key of the text it was made of, a review edited since read as
 * having none.
 */
class ReviewVectorRepository(private val store: ReviewStore) : VectorsByEncoder {

    /**
     * The vectors by [encoder] of the [reviews] made of their texts as they are now, by review; a review of none left
     * out.
     */
    fun of(encoder: String, reviews: Collection<StoredReview>): Map<StoredReview, FloatArray> {
        val asked =
            reviews.filter { it.textKey != null }.distinct().sortedWith(compareBy({ it.itemId }, { it.reviewId }))
        if (asked.isEmpty()) return emptyMap()
        val values =
            store.db.multiGetAsList(
                List(asked.size) { store.vectors },
                asked.map { ReviewStore.vectorKey(encoder, it.itemId, it.reviewId) },
            )
        return asked.indices
            .mapNotNull { i ->
                values[i]?.takeIf { textKeyOf(it) == asked[i].textKey }?.let { asked[i] to vectorOf(it) }
            }
            .toMap()
    }

    /** The vectors by [encoder] of the [rows] kept, each in place of its review's kept before. */
    fun save(encoder: String, rows: List<EncodedReview>) =
        store.writing.withLock {
            val keys = rows.map { ReviewStore.vectorKey(encoder, it.itemId, it.reviewId) }
            val kept = store.db.multiGetAsList(List(keys.size) { store.vectors }, keys)
            WriteBatch().use { batch ->
                rows.forEachIndexed { i, r ->
                    val bytes =
                        ByteBuffer.allocate(Long.SIZE_BYTES).putLong(r.textKey).array() + ByteVectors.pack(r.vector)
                    batch.put(store.vectors, keys[i], bytes)
                }
                store.addTo(batch, ReviewStore.encodedCount(encoder), kept.count { it == null }.toLong())
                store.write(batch)
            }
        }

    /**
     * Every item's reviews that have a vector by [encoder], streamed item by item in the order of their keys as (review
     * id, vector): one pass over the vectors of the encoder.
     */
    fun forEachItemVectors(encoder: String, action: (itemId: Long, reviews: List<Pair<String, FloatArray>>) -> Unit) {
        var current: Long? = null
        val list = ArrayList<Pair<String, FloatArray>>()
        store.forEachIn(store.vectors, ReviewStore.encoderKey(encoder), ReviewStore.afterEncoder(encoder)) { key, value
            ->
            val (_, item, review) = ReviewStore.ofVectorKey(key)
            if (item != current) {
                current?.let { action(it, list.toList()) }
                list.clear()
                current = item
            }
            list += review to vectorOf(value)
        }
        current?.let { action(it, list.toList()) }
    }

    /** How many reviews have a vector by [encoder], as the writes told it: nothing counted. */
    fun countEncoded(encoder: String): Int = store.count(ReviewStore.encodedCount(encoder)).toInt()

    /** An encoder other than [encoder] some vector is kept by: the first one below it, else above. */
    override fun otherEncoder(encoder: String): String? =
        store
            .firstFrom(store.vectors, byteArrayOf())
            ?.let { ReviewStore.ofVectorKey(it).first }
            ?.takeIf { it != encoder }
            ?: store.firstFrom(store.vectors, ReviewStore.afterEncoder(encoder))?.let {
                ReviewStore.ofVectorKey(it).first
            }

    override fun countOf(encoder: String): Int = countEncoded(encoder)

    /** At most [portion] vectors of the [encoder] dropped, the first in the order of their keys; how many. */
    override fun dropOf(encoder: String, portion: Int): Int =
        store.writing.withLock {
            val keys = ArrayList<ByteArray>()
            store.db.newIterator(store.vectors).use { cursor ->
                cursor.seek(ReviewStore.encoderKey(encoder))
                while (
                    cursor.isValid && keys.size < portion && ReviewStore.ofVectorKey(cursor.key()).first == encoder
                ) {
                    keys += cursor.key()
                    cursor.next()
                }
            }
            WriteBatch().use { batch ->
                keys.forEach { batch.delete(store.vectors, it) }
                store.addTo(batch, ReviewStore.encodedCount(encoder), -keys.size.toLong())
                store.write(batch)
            }
            keys.size
        }

    /** Every vector of the reviews of the item gone, of every encoder, as the work is removed. */
    fun forget(itemId: Long) =
        store.writing.withLock {
            var at = store.firstFrom(store.vectors, byteArrayOf())
            while (at != null) {
                val encoder = ReviewStore.ofVectorKey(at).first
                val from = ReviewStore.encoderKey(encoder) + ReviewStore.itemKey(itemId)
                val to = ReviewStore.encoderKey(encoder) + ReviewStore.afterItem(itemId)
                var n = 0L
                store.forEachIn(store.vectors, from, to) { _, _ -> n++ }
                WriteBatch().use { batch ->
                    batch.deleteRange(store.vectors, from, to)
                    store.addTo(batch, ReviewStore.encodedCount(encoder), -n)
                    store.write(batch)
                }
                at = store.firstFrom(store.vectors, ReviewStore.afterEncoder(encoder))
            }
        }

    private companion object {
        fun textKeyOf(bytes: ByteArray): Long = ByteBuffer.wrap(bytes).getLong()

        fun vectorOf(bytes: ByteArray): FloatArray = ByteVectors.unpack(bytes.copyOfRange(Long.SIZE_BYTES, bytes.size))
    }
}
