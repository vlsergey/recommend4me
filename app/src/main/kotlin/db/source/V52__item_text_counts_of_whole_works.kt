package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V52__item_text_counts_of_whole_works::class.java)

/**
 * The counts of a work's kept texts are of a whole work alone (PartCounts.totalled): those an older version summed of
 * some chapters of a work whose other chapters on the site have no text kept — the paid chapters of author.today — are
 * no size of it and go, the work dated so for the index of the list to write it anew. The chapters with no text read a
 * portion of the rows at a time, in their order in the file, the log told how far — of ficbook's dump, millions —; the
 * works found so cleared a portion at a time, each kept as it is done: done again from its start if broken off, what it
 * clears twice it clears alike.
 */
@Suppress("ClassName")
class V52__item_text_counts_of_whole_works : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val partial = partial(c)
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            var cleared = 0
            c.prepareStatement(CLEARED).use { u ->
                partial.sorted().chunked(PORTION.toInt()).forEach { works ->
                    works.forEach {
                        u.setLong(1, it)
                        u.addBatch()
                    }
                    cleared += u.executeBatch().sum()
                    c.commit()
                }
            }
            log.info("the counts of the kept texts of {} works of chapters with no text gone", cleared)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The works a chapter on the site of has no text kept, of a walk over the chapters. */
    private fun partial(c: Connection): Set<Long> {
        val last =
            c.createStatement().use { s ->
                s.executeQuery("SELECT COALESCE(MAX(_ROWID_), 0) FROM part").use { r ->
                    r.next()
                    r.getLong(1)
                }
            }
        val progress = LoggedProgress(log, "the chapters with no text kept looked for", last)
        val out = HashSet<Long>()
        var from = 1L
        c.prepareStatement(
                "SELECT item_id FROM part WHERE _ROWID_ BETWEEN ? AND ? AND content_hash IS NULL " +
                    "AND taken_off_at IS NULL"
            )
            .use { s ->
                while (from <= last) {
                    s.setLong(1, from)
                    s.setLong(2, from + PORTION - 1)
                    s.executeQuery().use { r -> while (r.next()) out += r.getLong(1) }
                    progress.advance(minOf(PORTION, last - from + 1))
                    from += PORTION
                }
            }
        progress.ended()
        return out
    }

    private companion object {
        /** The rows read, and the works cleared, at a time. */
        const val PORTION = 10_000L

        /** The counts of a work's kept texts cleared, of a work that has some. */
        const val CLEARED =
            "UPDATE item SET text_words = NULL, text_chars = NULL, text_letters_1 = NULL, text_letters_2 = NULL, " +
                "text_letters_3 = NULL, text_punctuation_1 = NULL, text_punctuation_2 = NULL, text_spaces = NULL, " +
                "text_breaks = NULL, text_other = NULL, changed_at = CURRENT_TIMESTAMP, " +
                "chapters_at = CURRENT_TIMESTAMP " +
                "WHERE internal_id = ? AND (text_chars IS NOT NULL OR text_letters_1 IS NOT NULL)"
    }
}
