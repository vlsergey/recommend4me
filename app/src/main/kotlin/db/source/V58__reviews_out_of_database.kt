package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.review.EncodedReview
import io.github.vlsergey.recommend4me.review.ReviewRepository
import io.github.vlsergey.recommend4me.review.ReviewStore
import io.github.vlsergey.recommend4me.review.ReviewVectorRepository
import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.vector.ByteVectors
import java.sql.Connection
import java.sql.ResultSet
import java.time.OffsetDateTime
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V58__reviews_out_of_database::class.java)

/** A review as the database kept it, but its text: what its vector is moved by. */
private class KeptReview(val itemId: Long, val reviewId: String)

/**
 * THE REVIEWS AND THEIR VECTORS MOVED OUT OF THE DATABASE into the source's store of reviews ([ReviewStore], owner,
 * 2026-12-05: "the reviews and the vectors of the reviews go to RocksDB, by a migration"), once, before the next
 * migration drops their table (V59):
 * - every review, an item at a time ([ReviewRepository.save], as the application keeps one);
 * - every vector of the short texts kept of the text of a review — of whatever encoder — as the vector of every review
 *   of that text, its own ([ReviewVectorRepository.save]), then gone of the short texts.
 *
 * Every review and vector written before any vector is dropped, the store's log written through before: done again from
 * its start if broken off, it writes the same again, and a vector dropped already was moved before. A pass over the
 * reviews and one over the vectors of the short texts, in the order of their keys, how far told in the log. A migration
 * of the application's own code, given the store it writes to ([io.github.vlsergey.recommend4me.database.Database]).
 */
@Suppress("ClassName")
class V58__reviews_out_of_database(private val stored: Lazy<ReviewStore>) : BaseJavaMigration() {
    /** The store, opened as the migration runs: a file of no reviews to move opens it not at its start. */
    private val store
        get() = stored.value

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val byText = reviews(c)
        val moved = vectors(c, byText)
        store.db.flushWal(true)
        drop(c, moved)
    }

    /** Every review written to the store, an item at a time; the reviews of a text, by the text's key. */
    private fun reviews(c: Connection): Map<Long, List<KeptReview>> {
        val repository = ReviewRepository(store)
        val byText = HashMap<Long, MutableList<KeptReview>>()
        val progress = LoggedProgress(log, "the reviews moved out", count(c, "review"))
        var item: Long? = null
        val list = ArrayList<ReviewData>()
        fun flush() = item?.let { repository.save(it, list.toList()) }
        streamed(
            c,
            "SELECT item_id, review_id, author, stars, content, posted_at, text_key FROM review ORDER BY item_id",
        ) { r ->
            val id = r.getLong("item_id")
            if (id != item) {
                flush()
                list.clear()
                item = id
            }
            val review = r.getString("review_id")
            val stars = r.getDouble("stars").takeUnless { r.wasNull() }
            val posted = r.getObject("posted_at", OffsetDateTime::class.java)?.toInstant()
            list += ReviewData(review, r.getString("author"), stars, r.getString("content"), posted)
            r.getLong("text_key")
                .takeUnless { r.wasNull() }
                ?.let {
                    byText.getOrPut(it) { ArrayList() } += KeptReview(id, review)
                }
            progress.advance()
        }
        flush()
        progress.ended()
        return byText
    }

    /** The vectors of the texts of the reviews written as theirs, by encoder; the keys of the texts moved. */
    private fun vectors(c: Connection, byText: Map<Long, List<KeptReview>>): List<Long> {
        val repository = ReviewVectorRepository(store)
        val moved = ArrayList<Long>()
        val portion = HashMap<String, MutableList<EncodedReview>>()
        fun flush() {
            portion.forEach { (encoder, rows) -> repository.save(encoder, rows) }
            portion.clear()
        }
        val progress =
            LoggedProgress(log, "the vectors of the short texts read for the reviews'", count(c, "phrase_vector"))
        streamed(c, "SELECT text_key, encoder, vec FROM phrase_vector ORDER BY text_key") { r ->
            val key = r.getLong("text_key")
            byText[key]?.let { reviews ->
                val vector = ByteVectors.unpack(r.getBytes("vec"))
                val rows = portion.getOrPut(r.getString("encoder")) { ArrayList() }
                reviews.forEach { rows += EncodedReview(it.itemId, it.reviewId, key, vector) }
                moved += key
                if (portion.values.sumOf { it.size } >= PORTION) flush()
            }
            progress.advance()
        }
        flush()
        progress.ended()
        return moved
    }

    /** The vectors of the short texts [keys] — moved to their reviews — dropped, a portion at a time. */
    private fun drop(c: Connection, keys: List<Long>) {
        if (keys.isEmpty()) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress =
                LoggedProgress(log, "the vectors of the reviews dropped of the short texts", keys.size.toLong())
            c.prepareStatement("DELETE FROM phrase_vector WHERE text_key = ?").use { d ->
                keys.chunked(PORTION).forEach { chunk ->
                    chunk.forEach {
                        d.setLong(1, it)
                        d.addBatch()
                    }
                    d.executeBatch()
                    c.commit()
                    progress.advance(chunk.size.toLong())
                }
            }
            progress.ended()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    private fun count(c: Connection, table: String): Long =
        c.createStatement().use { s ->
            s.executeQuery("SELECT COUNT(*) FROM $table").use { r ->
                r.next()
                r.getLong(1)
            }
        }

    private fun streamed(c: Connection, sql: String, each: (ResultSet) -> Unit) =
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery(sql).use { r -> while (r.next()) each(r) }
        }

    private companion object {
        /** The rows streamed from the database at a time: memory, not meaning. */
        const val STREAMED = 1000

        /** The vectors written, or dropped and committed, at a time. */
        const val PORTION = 5000
    }
}
