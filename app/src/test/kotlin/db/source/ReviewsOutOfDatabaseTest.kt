package db.source

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.review.ReviewRepository
import io.github.vlsergey.recommend4me.review.ReviewStore
import io.github.vlsergey.recommend4me.review.ReviewVectorRepository
import io.github.vlsergey.recommend4me.vector.Vectors
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.flywaydb.core.Flyway

/**
 * A source's file of the time the reviews were kept in it and their vectors among the short texts' — in half precision,
 * as before V55 —, migrated ([V58__reviews_out_of_database], V59): every review in the store of reviews as it was, the
 * vector of a text every review of it has as its own, the vectors of the short texts no review is of kept, the table of
 * the reviews gone.
 */
class ReviewsOutOfDatabaseTest {

    @Test
    fun `the reviews and their vectors moved to the store of reviews`() {
        val folder = Files.createTempDirectory("reviews-out")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("52").load().migrate()
        val posted = Instant.parse("2026-01-02T03:04:05Z")
        val shared = Vectors.unit(FloatArray(DIM) { it + 1f })
        val name = Vectors.unit(FloatArray(DIM) { DIM - it.toFloat() })
        val (first, second) =
            DriverManager.getConnection(url, "sa", "").use { c ->
                val first = item(c, "w1")
                val second = item(c, "w2")
                review(c, first, "a", "Alice", 4.5, posted, "  Great   game \n fun ")
                review(c, first, "b", null, null, null, "no vector yet")
                review(c, second, "c", "Bob", 1.0, posted, "Great   game\nfun")
                phrase(c, Vectors.keyOf("Great   game\nfun"), shared)
                phrase(c, Vectors.keyOf("a character's name"), name)
                first to second
            }
        PartStore(folder).use { parts ->
            ReviewStore(folder).use { store ->
                val code =
                    listOf(V53__texts_not_encoded_dropped(parts, emptySet()), V58__reviews_out_of_database(store))
                Database("test/source", file, "source", code = code).use { db ->
                    val reviews = ReviewRepository(store)
                    assertEquals(3, reviews.total())
                    val ofFirst = reviews.ofItem(first)
                    assertEquals(listOf("a", "b"), ofFirst.map { it.reviewId })
                    with(ofFirst.first()) {
                        assertEquals("Alice", author)
                        assertEquals(4.5, stars)
                        assertEquals(posted, postedAt)
                        assertEquals("  Great   game \n fun ", content)
                    }
                    val vectors = ReviewVectorRepository(store)
                    val all = ofFirst + reviews.ofItem(second)
                    val read = vectors.of(BIG, all)
                    assertEquals(setOf("a", "c"), read.keys.map { it.reviewId }.toSet())
                    read.values.forEach { v -> assertTrue(v.indices.all { abs(v[it] - shared[it]) <= STEP }) }
                    assertEquals(2, vectors.countEncoded(BIG))
                    assertEquals(
                        listOf(Vectors.keyOf("a character's name")),
                        db.dsl.fetch("SELECT text_key FROM phrase_vector").map { it.get(0, Long::class.java) },
                    )
                    val tables = "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'REVIEW'"
                    assertEquals(0, (db.dsl.fetchValue(tables) as Number).toInt(), "the table of the reviews gone")
                }
            }
        }
    }

    private fun item(c: Connection, site: String): Long {
        c.createStatement().use {
            it.execute(
                "INSERT INTO item (site_id, url, title, version, updated_at, first_seen_at) " +
                    "VALUES ('$site', 'u', 't', '', NOW(), NOW())"
            )
            return it.executeQuery("SELECT internal_id FROM item WHERE site_id = '$site'").use { r ->
                r.next()
                r.getLong(1)
            }
        }
    }

    private fun review(
        c: Connection,
        item: Long,
        id: String,
        author: String?,
        stars: Double?,
        at: Instant?,
        text: String,
    ) =
        c.prepareStatement(
                "INSERT INTO review (item_id, review_id, author, stars, content, posted_at, text_key) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)"
            )
            .use {
                val key = text.lines().joinToString("\n") { l -> l.trim() }.trim().let(Vectors::keyOf)
                listOf(item, id, author, stars, text, at?.atOffset(ZoneOffset.UTC), key).forEachIndexed { i, v ->
                    it.setObject(i + 1, v)
                }
                it.executeUpdate()
            }

    private fun phrase(c: Connection, key: Long, vector: FloatArray) =
        c.prepareStatement("INSERT INTO phrase_vector (text_key, encoder, vec) VALUES (?, ?, ?)").use {
            it.setLong(1, key)
            it.setString(2, BIG)
            it.setBytes(3, Vectors.half(vector))
            it.executeUpdate()
        }

    private companion object {
        const val BIG = "big"
        const val DIM = 8

        /** A step of the scale of a unit vector of [DIM] numbers kept a byte a number, and half precision's over it. */
        const val STEP = 0.01f
    }
}
