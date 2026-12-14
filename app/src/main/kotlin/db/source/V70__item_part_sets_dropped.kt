package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V70__item_part_sets_dropped::class.java)

/**
 * THE SETS OF THE WINDOWS OF THE CHAPTERS' TEXT GO (owner, 2026-12-14: "no one influencing the grade directly or
 * indirectly must read the vectors of the text's windows"; "the vectors of the windows are a part of the plugin of the
 * search by meaning"): the vectors made of every work's windows as one set (`set_vector` of the kind `PARTS`) were read
 * by the models of the grades and of the fields, and nothing reads them now. A portion of the items at a time, by their
 * numbers, each kept as it is done, how far told in the log, how many went told at its end; done again from its start
 * if broken off.
 */
@Suppress("ClassName")
class V70__item_part_sets_dropped : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val last = lastNumber(c)
        if (last == 0L) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress = LoggedProgress(log, "the sets of the chapters' windows dropped", last)
            var dropped = 0L
            c.prepareStatement("DELETE FROM set_vector WHERE item_id > ? AND item_id <= ? AND kind = 'PARTS'").use { d
                ->
                var from = 0L
                while (from < last) {
                    val to = minOf(from + PORTION, last)
                    d.setLong(1, from)
                    d.setLong(2, to)
                    dropped += d.executeUpdate()
                    c.commit()
                    progress.advance(to - from)
                    from = to
                }
            }
            progress.ended()
            log.info("The sets of the chapters' windows of {} items dropped", dropped)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The greatest number of an item with a set; 0 of none. */
    private fun lastNumber(c: Connection): Long =
        c.createStatement().use { s ->
            s.executeQuery("SELECT COALESCE(MAX(item_id), 0) FROM set_vector").use { r ->
                if (r.next()) r.getLong(1) else 0L
            }
        }

    private companion object {
        /** The items of a portion, by their numbers. */
        const val PORTION = 10_000L
    }
}
