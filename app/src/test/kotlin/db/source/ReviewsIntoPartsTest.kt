package db.source

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.review.ReviewRecord
import io.github.vlsergey.recommend4me.review.ReviewRepository
import io.github.vlsergey.recommend4me.review.ReviewStore
import io.github.vlsergey.recommend4me.review.ReviewVectorRepository
import io.github.vlsergey.recommend4me.vector.ByteVectors
import io.github.vlsergey.recommend4me.vector.Vectors
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.flywaydb.core.Flyway
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.DBOptions
import org.rocksdb.RocksDB

/**
 * A source's folder of the time its reviews were kept in a store of their own (`reviews/`, as V58 first wrote them),
 * migrated ([V60__reviews_into_parts]): every review, every vector and the counts in the store of the parts as they
 * were, the old folder gone.
 */
class ReviewsIntoPartsTest {

    @Test
    fun `the reviews and their vectors moved into the store of the parts`() {
        val folder = Files.createTempDirectory("reviews-into-parts")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("52").load().migrate()
        val posted = Instant.parse("2026-01-02T03:04:05Z")
        val vector = Vectors.unit(FloatArray(DIM) { it + 1f })
        oldStore(folder, posted, vector)
        PartStore(folder, whenAsked = false).use { parts ->
            val store = parts.reviews
            val code =
                listOf(
                    V53__texts_not_encoded_dropped(parts, emptySet()),
                    V58__reviews_out_of_database(lazyOf(store)),
                    V60__reviews_into_parts(lazyOf(store), folder),
                )
            Database("test/source", file, "source", code = code).close()
            val reviews = ReviewRepository(store)
            assertEquals(2, reviews.total())
            val read = reviews.ofItem(ITEM)
            assertEquals(listOf("a", "b"), read.map { it.reviewId })
            with(read.first()) {
                assertEquals("Alice", author)
                assertEquals(4.5, stars)
                assertEquals(posted, postedAt)
                assertEquals("Great game", content)
            }
            val vectors = ReviewVectorRepository(store)
            val kept = vectors.of(BIG, read).values.single()
            assertTrue(kept.indices.all { abs(kept[it] - vector[it]) <= STEP })
            assertEquals(1, vectors.countEncoded(BIG))
            assertFalse(Files.exists(folder.resolve("reviews")), "the old store's folder gone")
        }
    }

    /** The old store, as V58 first wrote it: two reviews of the item, a vector of one, their counts. */
    private fun oldStore(folder: Path, posted: Instant, vector: FloatArray) {
        val handles = ArrayList<ColumnFamilyHandle>()
        DBOptions().setCreateIfMissing(true).setCreateMissingColumnFamilies(true).use { options ->
            RocksDB.open(
                    options,
                    Files.createDirectories(folder.resolve("reviews")).toString(),
                    listOf(RocksDB.DEFAULT_COLUMN_FAMILY, "review".toByteArray(), "vector".toByteArray()).map {
                        ColumnFamilyDescriptor(it)
                    },
                    handles,
                )
                .use { db ->
                    val (counts, reviews, vectors) = handles
                    db.put(reviews, ReviewStore.reviewKey(ITEM, "a"), ReviewRecord.bytesOf("Alice", 4.5, posted, TEXT))
                    db.put(reviews, ReviewStore.reviewKey(ITEM, "b"), ReviewRecord.bytesOf(null, null, null, "Meh"))
                    db.put(
                        vectors,
                        ReviewStore.vectorKey(BIG, ITEM, "a"),
                        long(Vectors.keyOf(TEXT)) + ByteVectors.pack(vector),
                    )
                    db.put(counts, ReviewStore.REVIEWS.toByteArray(), long(2))
                    db.put(counts, ReviewStore.encodedCount(BIG).toByteArray(), long(1))
                    handles.forEach(ColumnFamilyHandle::close)
                }
        }
    }

    private fun long(value: Long) = ByteBuffer.allocate(Long.SIZE_BYTES).putLong(value).array()

    private companion object {
        const val ITEM = 7L
        const val BIG = "big"
        const val DIM = 8
        const val TEXT = "Great game"

        /** A step of the scale of a unit vector of [DIM] numbers kept a byte a number. */
        const val STEP = 0.01f
    }
}
