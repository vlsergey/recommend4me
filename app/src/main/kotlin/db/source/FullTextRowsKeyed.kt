package db.source

import io.github.vlsergey.recommend4me.fulltext.SiteCentres
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import java.sql.PreparedStatement
import org.slf4j.LoggerFactory

/**
 * THE ROWS OF A SITE'S FILE TOLD THE KEYS OF THE CENTRES THEIR FULL-TEXT VECTORS ARE MADE BY
 * ([V86__full_text_vectors_factored]): the chapters the key of the [site]'s chapters, every text that of its own, by
 * the connection [c].
 */
internal class FullTextRowsKeyed(private val c: Connection, private val site: SiteCentres) {
    /**
     * The rows told the keys of the centres their full-text vectors are made by now, the chapters [left] of none told
     * of none: [KEYED] works at a time, each portion committed as it is done and how far told in the log — one
     * statement over every row of ficbook's held the start silent for 13 minutes (2026-12-16).
     */
    fun keyed(left: List<Pair<String, String>>) {
        val keys = textKeys()
        val span = itemSpan()
        val progress = LoggedProgress(log, "the rows keyed by the site's centres", (span.last - span.first) / KEYED + 1)
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            portions(keys, span, progress)
            c.prepareStatement("UPDATE part SET full_text = NULL WHERE item_id = ? AND part_id = ?").use { q ->
                left.forEach { (itemId, partId) ->
                    q.setLong(1, itemId.toLong())
                    q.setString(2, partId)
                    q.executeUpdate()
                }
            }
            c.commit()
        } finally {
            c.autoCommit = autoCommit
        }
        progress.ended()
    }

    /** The rows of the works of the [span] told the keys of the site's centres, a portion at a time, each committed. */
    private fun portions(keys: List<String>, span: LongRange, progress: LoggedProgress) =
        c.prepareStatement(CHAPTERS_KEYED).use { chapters ->
            (if (keys.isEmpty()) null else c.prepareStatement(textsKeyed(keys.size))).use { texts ->
                span.step(KEYED).forEach { from ->
                    chaptersOf(chapters, from)
                    if (texts != null) textsOf(texts, keys, from)
                    c.commit()
                    progress.advance()
                }
            }
        }

    /** The chapters of the [KEYED] works from [from] told by the statement [chapters] the key of the site's centre. */
    private fun chaptersOf(chapters: PreparedStatement, from: Long) {
        chapters.setString(1, site.chapters.key)
        chapters.setLong(2, from)
        chapters.setLong(2 + 1, from + KEYED - 1)
        chapters.executeUpdate()
    }

    /** The texts of the [KEYED] works from [from] told by the statement [texts] the keys of the site's centres. */
    private fun textsOf(texts: PreparedStatement, keys: List<String>, from: Long) {
        keys.forEachIndexed { k, key ->
            texts.setString(2 * k + 1, key)
            texts.setString(2 * k + 2, site.text(key).key)
        }
        texts.setLong(2 * keys.size + 1, from)
        texts.setLong(2 * keys.size + 2, from + KEYED - 1)
        texts.executeUpdate()
    }

    /** The keys of the texts with full-text vectors. */
    private fun textKeys(): List<String> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT DISTINCT text_key FROM text_vector WHERE full_text IS NOT NULL").use { r ->
                generateSequence { if (r.next()) r.getString(1) else null }.toList()
            }
        }

    /** The numbers of the works of the first and the last of the rows with full-text vectors. */
    private fun itemSpan(): LongRange =
        c.createStatement().use { s ->
            s.executeQuery(
                    "SELECT MIN(item_id), MAX(item_id) FROM (SELECT item_id FROM part WHERE full_text IS NOT NULL " +
                        "UNION ALL SELECT item_id FROM text_vector WHERE full_text IS NOT NULL)"
                )
                .use { r -> if (r.next()) r.getLong(1)..r.getLong(2) else LongRange.EMPTY }
        }

    /** The statement telling the texts of a portion of works the keys of their centres, of [keys] kinds of text. */
    private fun textsKeyed(keys: Int) =
        "UPDATE text_vector SET full_text = CASE text_key ${"WHEN ? THEN ? ".repeat(keys)}END " +
            "WHERE item_id BETWEEN ? AND ? AND full_text IS NOT NULL"

    private companion object {
        private val log = LoggerFactory.getLogger(FullTextRowsKeyed::class.java)

        /** The works whose rows are keyed anew in one portion, committed. */
        const val KEYED = 10_000L

        /** The statement telling the chapters of a portion of works the key of their centre. */
        const val CHAPTERS_KEYED =
            "UPDATE part SET full_text = ? WHERE item_id BETWEEN ? AND ? AND full_text IS NOT NULL"
    }
}
