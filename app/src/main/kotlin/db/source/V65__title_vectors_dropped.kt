package db.source

import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.part.PieceRepository
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.Timestamp
import java.time.Instant
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V65__title_vectors_dropped::class.java)

/**
 * THE VECTORS OF THE TITLES DROPPED, AS OF EVERY TEXT THE SOURCE ENCODES NO MORE: of every text of the source's items
 * not among the [encoded] — the source's texts the models read or the search reads by meaning, as the application reads
 * them ([io.github.vlsergey.recommend4me.textvector.TextVectors.blocks]) — the vector, and its pieces and full-text
 * vectors of the [store]; the item dated as its vectors changed (`vectors_at`), its document of the index of the list
 * written anew. A title is encoded no more (owner, 2026-12-07: "there is no sense in keeping the vectors of the fields
 * so that they take more room than the fields themselves"): its vector took 33 times the bytes of the title, the
 * duplicates compare titles by their letters. A portion of the texts at a time, each kept as it is done, how far told
 * in the log; done again from its start if broken off, what it drops twice it drops alike. A migration of the
 * application's own code, given what it reads ([io.github.vlsergey.recommend4me.database.Database]).
 */
@Suppress("ClassName")
class V65__title_vectors_dropped(private val store: PartStore, private val encoded: Set<String>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val gone = gone(c)
        if (gone.isEmpty()) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val now = Timestamp.from(Instant.now())
            val progress = LoggedProgress(log, "the vectors of the texts encoded no more dropped", gone.size.toLong())
            c.prepareStatement("DELETE FROM text_vector WHERE item_id = ? AND text_key = ?").use { d ->
                c.prepareStatement("UPDATE item SET vectors_at = ? WHERE internal_id = ?").use { u ->
                    gone.chunked(PORTION).forEach { portion ->
                        drop(portion, d, u, now)
                        c.commit()
                        progress.advance(portion.size.toLong())
                    }
                }
            }
            progress.ended()
            log.info("the vectors of {} texts encoded no more dropped", gone.size)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /**
     * The texts of the [portion] dropped of the file by [d], their items dated [now] by [u], then their pieces and
     * full-text vectors of the store: the pieces of a text dropped in the file alone are of nothing.
     */
    private fun drop(portion: List<Pair<Long, String>>, d: PreparedStatement, u: PreparedStatement, now: Timestamp) {
        portion.forEach { (item, key) ->
            d.setLong(1, item)
            d.setString(2, key)
            d.addBatch()
        }
        d.executeBatch()
        portion
            .map { it.first }
            .distinct()
            .forEach { item ->
                u.setTimestamp(1, now)
                u.setLong(2, item)
                u.addBatch()
            }
        u.executeBatch()
        portion.forEach { (item, key) ->
            store.fullText.delete(item.toString(), PieceRepository.textKey(key))
            store.pieces.delete(item.toString(), PieceRepository.textKey(key))
        }
    }

    /**
     * The texts kept of a key not [encoded], item and key: of the index of what is kept (`text_vector_kept`), the
     * vectors themselves not read.
     */
    private fun gone(c: Connection): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT item_id, text_key FROM text_vector USE INDEX (text_vector_kept)").use { r ->
                while (r.next()) r.getString(2).takeIf { it !in encoded }?.let { out += r.getLong(1) to it }
            }
        }
        return out
    }

    private companion object {
        /** The texts dropped and committed at a time. */
        const val PORTION = 5000

        /** The rows of the texts read at a time. */
        const val STREAMED = 10_000
    }
}
