package db.source

import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.part.PieceRepository
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V53__texts_not_encoded_dropped::class.java)

/**
 * THE VECTORS OF THE TEXTS THE SOURCE ENCODES NO MORE DROPPED: of every text of the source's items not among the
 * [encoded] — the source's texts the models read or the search reads by meaning, and the title, as the application
 * reads them ([io.github.vlsergey.recommend4me.textvector.TextVectors.blocks]) — the vector, and its pieces and
 * full-text vectors of the [store]. The site's line of pairings and characters is read by meaning no more (owner,
 * 2026-12-05: "the pairings come through the facets of the characters"), a million vectors of ficbook's alone. A
 * portion of the texts at a time, each kept as it is done, how far told in the log; done again from its start if broken
 * off, what it drops twice it drops alike. A migration of the application's own code, given what it reads
 * ([io.github.vlsergey.recommend4me.database.Database]).
 */
@Suppress("ClassName")
class V53__texts_not_encoded_dropped(private val store: PartStore, private val encoded: Set<String>) :
    BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val gone = gone(c)
        if (gone.isEmpty()) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress = LoggedProgress(log, "the vectors of the texts encoded no more dropped", gone.size.toLong())
            c.prepareStatement("DELETE FROM text_vector WHERE item_id = ? AND text_key = ?").use { d ->
                gone.chunked(PORTION).forEach { portion ->
                    portion.forEach { (item, key) ->
                        d.setLong(1, item)
                        d.setString(2, key)
                        d.addBatch()
                    }
                    d.executeBatch()
                    c.commit()
                    // Of the texts dropped in the file: the pieces of one dropped there alone are of nothing
                    portion.forEach { (item, key) ->
                        store.fullText.delete(item.toString(), PieceRepository.textKey(key))
                        store.pieces.delete(item.toString(), PieceRepository.textKey(key))
                    }
                    progress.advance(portion.size.toLong())
                }
            }
            progress.ended()
            log.info("the vectors of {} texts encoded no more dropped", gone.size)
        } finally {
            c.autoCommit = autoCommit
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
