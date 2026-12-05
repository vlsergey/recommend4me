package io.github.vlsergey.recommend4me.review

import java.nio.ByteBuffer
import java.util.Arrays
import java.util.concurrent.locks.ReentrantLock
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.rocksdb.WriteOptions

/**
 * A SOURCE'S REVIEWS AND THEIR VECTORS, OUTSIDE ITS DATABASE (owner, 2026-12-05: "the reviews and the vectors of the
 * reviews go to RocksDB"), in the store of the texts of its parts ([io.github.vlsergey.recommend4me.part.PartStore]),
 * beside the texts and their vectors (owner, 2026-12-05: "put it into the same base where the texts and the texts'
 * vectors are"): one store of a source, one log, a batch written to several families at once. Three families of it:
 * - [reviews]: a review by its item and its id ([reviewKey]) — its author, stars, date and text ([ReviewRecord]),
 *   compressed by zstd with a dictionary trained on the reviews themselves;
 * - [vectors]: a review's vector by the encoder, its item and its id ([vectorKey]) — the key of the text it was made of
 *   and the vector a byte a number ([io.github.vlsergey.recommend4me.vector.ByteVectors]): the review's own, never
 *   shared with another of the same words;
 * - the counts: how many reviews there are ([REVIEWS]) and how many vectors of every encoder ([encodedCount]), told by
 *   the writes that change them, under one lock ([writing]) — never counted at a reading.
 *
 * A value written goes to the store's log first: a stop between keeps it, or loses it whole.
 */
class ReviewStore
internal constructor(
    internal val db: RocksDB,
    internal val reviews: ColumnFamilyHandle,
    internal val vectors: ColumnFamilyHandle,
    private val counts: ColumnFamilyHandle,
) : AutoCloseable {
    private val writeOptions = WriteOptions()

    /** Every write of the store: the counts read, changed and written with what they count, by one writer at a time. */
    internal val writing = ReentrantLock()

    /** The count [name] as the writes told it; nought of none. */
    internal fun count(name: String): Long =
        db.get(counts, name.toByteArray())?.let { ByteBuffer.wrap(it).getLong() } ?: 0L

    /** The count [name] changed by [by] in the [batch], with what it counts: under [writing] alone. */
    internal fun addTo(batch: WriteBatch, name: String, by: Long) {
        check(writing.isHeldByCurrentThread)
        if (by != 0L)
            batch.put(
                counts,
                name.toByteArray(),
                ByteBuffer.allocate(Long.SIZE_BYTES).putLong(count(name) + by).array(),
            )
    }

    internal fun write(batch: WriteBatch) = db.write(writeOptions, batch)

    /** Every value of the [family] from the key [from] on, before the key [to], in the order of the keys. */
    internal fun forEachIn(
        family: ColumnFamilyHandle,
        from: ByteArray,
        to: ByteArray,
        action: (key: ByteArray, value: ByteArray) -> Unit,
    ) =
        db.newIterator(family).use { cursor ->
            cursor.seek(from)
            while (cursor.isValid && Arrays.compareUnsigned(cursor.key(), to) < 0) {
                action(cursor.key(), cursor.value())
                cursor.next()
            }
        }

    /** The first key of the [family] from the key [from] on; none past the last. */
    internal fun firstFrom(family: ColumnFamilyHandle, from: ByteArray): ByteArray? =
        db.newIterator(family).use { cursor ->
            cursor.seek(from)
            if (cursor.isValid) cursor.key() else null
        }

    /** What the store's view holds of its own: closed by the store it is of, before the store. */
    override fun close() = writeOptions.close()

    internal companion object {
        /** The count of the reviews kept. */
        const val REVIEWS = "reviews"

        /** The count of the vectors kept of the [encoder]. */
        fun encodedCount(encoder: String) = "encoded:$encoder"

        /** Between an encoder and an item in a key of a vector: no encoder's id has it. */
        const val SEPARATOR = 0.toByte()

        /** The key of the item [itemId]: the first of its reviews', in the order of the items. */
        fun itemKey(itemId: Long): ByteArray = ByteBuffer.allocate(Long.SIZE_BYTES).putLong(itemId).array()

        /** Past every key of the item [itemId]: the next item's. */
        fun afterItem(itemId: Long): ByteArray = itemKey(itemId + 1)

        fun reviewKey(itemId: Long, reviewId: String): ByteArray =
            itemKey(itemId) + reviewId.toByteArray(Charsets.UTF_8)

        /** The item and the review of a key of [reviews]. */
        fun ofReviewKey(key: ByteArray): Pair<Long, String> =
            ByteBuffer.wrap(key).getLong() to String(key, Long.SIZE_BYTES, key.size - Long.SIZE_BYTES, Charsets.UTF_8)

        /** The first key of the vectors of the [encoder]. */
        fun encoderKey(encoder: String): ByteArray = encoder.toByteArray(Charsets.UTF_8) + SEPARATOR

        /** Past every key of the vectors of the [encoder]. */
        fun afterEncoder(encoder: String): ByteArray = encoder.toByteArray(Charsets.UTF_8) + (SEPARATOR + 1).toByte()

        fun vectorKey(encoder: String, itemId: Long, reviewId: String): ByteArray =
            encoderKey(encoder) + reviewKey(itemId, reviewId)

        /** The encoder, the item and the review of a key of [vectors]. */
        fun ofVectorKey(key: ByteArray): Triple<String, Long, String> {
            val at = key.indexOf(SEPARATOR)
            val (item, review) = ofReviewKey(key.copyOfRange(at + 1, key.size))
            return Triple(String(key, 0, at, Charsets.UTF_8), item, review)
        }
    }
}
