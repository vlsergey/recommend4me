package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import java.sql.Timestamp
import java.time.Instant
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V64__item_vectors_dated::class.java)

/**
 * THE DATE AN ITEM'S VECTORS LAST CHANGED FILLED: the column of the item (`vectors_at`, V63) the application sets as it
 * writes or drops a vector of its texts ([io.github.vlsergey.recommend4me.textvector.TextVectorRepository]): what the
 * index of the list tells by whether a document holds the vectors its source keeps, not by the vectors themselves
 * (owner, 2026-12-07: "compare the dates the data changed with the dates the vector changed"). Every item with a vector
 * kept is dated now — the documents of the index, of no date of their vectors, are written anew as the stage of the
 * vectors goes over them; an item of none is left of none. A portion of the items at a time, each kept as it is done,
 * how far told in the log; done again from its start if broken off, an item dated twice dated alike.
 */
@Suppress("ClassName")
class V64__item_vectors_dated : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val ids = itemsWithVectors(c)
        if (ids.isEmpty()) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val now = Timestamp.from(Instant.now())
            val progress = LoggedProgress(log, "the items dated by their vectors", ids.size.toLong())
            c.prepareStatement("UPDATE item SET vectors_at = ? WHERE internal_id = ?").use { u ->
                ids.asList().chunked(PORTION).forEach { portion ->
                    portion.forEach { id ->
                        u.setTimestamp(1, now)
                        u.setLong(2, id)
                        u.addBatch()
                    }
                    u.executeBatch()
                    c.commit()
                    progress.advance(portion.size.toLong())
                }
            }
            progress.ended()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /**
     * The items with a vector kept, in the order of their ids: of the index of what is kept (`text_vector_kept`), the
     * vectors themselves not read.
     */
    private fun itemsWithVectors(c: Connection): LongArray {
        val ids = HashSet<Long>()
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT item_id FROM text_vector USE INDEX (text_vector_kept)").use { r ->
                while (r.next()) ids += r.getLong(1)
            }
        }
        return ids.toLongArray().apply { sort() }
    }

    private companion object {
        /** The items dated and committed at a time. */
        const val PORTION = 5000

        /** The rows of the vectors read at a time. */
        const val STREAMED = 10_000
    }
}
