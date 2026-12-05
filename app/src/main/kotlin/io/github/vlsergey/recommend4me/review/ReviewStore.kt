package io.github.vlsergey.recommend4me.review

import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.util.Arrays
import java.util.concurrent.locks.ReentrantLock
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ColumnFamilyOptions
import org.rocksdb.CompressionOptions
import org.rocksdb.CompressionType
import org.rocksdb.DBOptions
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.rocksdb.WriteOptions

/**
 * THE STORE OF A SOURCE'S REVIEWS AND OF THEIR VECTORS, OUTSIDE ITS DATABASE (owner, 2026-12-05: "the reviews and the
 * vectors of the reviews go to RocksDB"): a RocksDB of its own in the source's folder, of three column families —
 * - [REVIEW]: a review by its item and its id ([reviewKey]) — its author, stars, date and text ([ReviewRecord]),
 *   compressed by zstd with a dictionary trained on the reviews themselves;
 * - [VECTOR]: a review's vector by the encoder, its item and its id ([vectorKey]) — the key of the text it was made of
 *   and the vector a byte a number ([io.github.vlsergey.recommend4me.vector.ByteVectors]): the review's own, never
 *   shared with another of the same words;
 * - the default one: how many reviews there are ([REVIEWS]) and how many vectors of every encoder ([encodedCount]),
 *   told by the writes that change them, under one lock ([writing]) — never counted at a reading.
 *
 * A value written goes to the store's log first: a stop between keeps it, or loses it whole.
 */
class ReviewStore(folder: Path) : AutoCloseable {
    private val handles = ArrayList<ColumnFamilyHandle>()
    private val options = DBOptions().setCreateIfMissing(true).setCreateMissingColumnFamilies(true)
    private val reviewOptions =
        ColumnFamilyOptions()
            .setCompressionType(CompressionType.ZSTD_COMPRESSION)
            .setCompressionOptions(
                CompressionOptions().setMaxDictBytes(DICTIONARY_BYTES).setZStdMaxTrainBytes(DICTIONARY_TRAINING_BYTES)
            )
            .setBottommostCompressionType(CompressionType.ZSTD_COMPRESSION)
            .setBottommostCompressionOptions(
                CompressionOptions()
                    .setEnabled(true)
                    .setMaxDictBytes(DICTIONARY_BYTES)
                    .setZStdMaxTrainBytes(DICTIONARY_TRAINING_BYTES)
            )
    // The vectors: numbers that do not compress, beside their keys — read in their order, an item after another
    private val vectorOptions = ColumnFamilyOptions().setCompressionType(CompressionType.NO_COMPRESSION)
    private val writeOptions = WriteOptions()

    internal val db: RocksDB

    init {
        RocksDB.loadLibrary()
        db =
            RocksDB.open(
                options,
                Files.createDirectories(folder.resolve(FOLDER)).toString(),
                listOf(
                    ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY, vectorOptions),
                    ColumnFamilyDescriptor(REVIEW.toByteArray(), reviewOptions),
                    ColumnFamilyDescriptor(VECTOR.toByteArray(), vectorOptions),
                ),
                handles,
            )
    }

    private val counts: ColumnFamilyHandle = handles[0]
    internal val reviews: ColumnFamilyHandle = handles[1]
    internal val vectors: ColumnFamilyHandle = handles[2]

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

    override fun close() {
        handles.forEach(ColumnFamilyHandle::close)
        db.close()
        listOf(options, reviewOptions, vectorOptions, writeOptions).forEach { it.close() }
    }

    internal companion object {
        /** The store's folder in the source's own. */
        const val FOLDER = "reviews"

        const val REVIEW = "review"
        const val VECTOR = "vector"

        /** The count of the reviews kept. */
        const val REVIEWS = "reviews"

        /** The count of the vectors kept of the [encoder]. */
        fun encodedCount(encoder: String) = "encoded:$encoder"

        /** Between an encoder and an item in a key of a vector: no encoder's id has it. */
        const val SEPARATOR = 0.toByte()

        /**
         * The dictionary zstd compresses the reviews of a file of the store with, trained on a hundred times as much.
         */
        const val DICTIONARY_BYTES = 64 * 1024
        const val DICTIONARY_TRAINING_BYTES = 100 * DICTIONARY_BYTES

        /** The key of the item [itemId]: the first of its reviews', in the order of the items. */
        fun itemKey(itemId: Long): ByteArray = ByteBuffer.allocate(Long.SIZE_BYTES).putLong(itemId).array()

        /** Past every key of the item [itemId]: the next item's. */
        fun afterItem(itemId: Long): ByteArray = itemKey(itemId + 1)

        fun reviewKey(itemId: Long, reviewId: String): ByteArray =
            itemKey(itemId) + reviewId.toByteArray(Charsets.UTF_8)

        /** The item and the review of a key of [REVIEW]. */
        fun ofReviewKey(key: ByteArray): Pair<Long, String> =
            ByteBuffer.wrap(key).getLong() to String(key, Long.SIZE_BYTES, key.size - Long.SIZE_BYTES, Charsets.UTF_8)

        /** The first key of the vectors of the [encoder]. */
        fun encoderKey(encoder: String): ByteArray = encoder.toByteArray(Charsets.UTF_8) + SEPARATOR

        /** Past every key of the vectors of the [encoder]. */
        fun afterEncoder(encoder: String): ByteArray = encoder.toByteArray(Charsets.UTF_8) + (SEPARATOR + 1).toByte()

        fun vectorKey(encoder: String, itemId: Long, reviewId: String): ByteArray =
            encoderKey(encoder) + reviewKey(itemId, reviewId)

        /** The encoder, the item and the review of a key of [VECTOR]. */
        fun ofVectorKey(key: ByteArray): Triple<String, Long, String> {
            val at = key.indexOf(SEPARATOR)
            val (item, review) = ofReviewKey(key.copyOfRange(at + 1, key.size))
            return Triple(String(key, 0, at, Charsets.UTF_8), item, review)
        }
    }
}
