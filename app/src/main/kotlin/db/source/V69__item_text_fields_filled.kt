package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V69__item_text_fields_filled::class.java)

/**
 * THE DATE OF AN ITEM'S TEXT FIELDS FILLED (owner, 2026-12-14: "split the date into the date of the text fields and the
 * date of the other fields"): the column (`text_fields_at`, V68) the application sets as it writes the item's title or
 * a text of its own, what the vectors of its texts are encoded by, while `data_at` is dated by the rest of what the
 * site says of it. Before, one date told both: every item's texts are dated as its data was — what a text changed since
 * the vectors were made last is still found changed. A portion of the items at a time, by their numbers, each kept as
 * it is done, how far told in the log; done again from its start if broken off, an item dated twice dated alike.
 */
@Suppress("ClassName")
class V69__item_text_fields_filled : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val last = lastNumber(c)
        if (last == 0L) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress = LoggedProgress(log, "the items' text fields dated", last)
            c.prepareStatement(
                    "UPDATE item SET text_fields_at = data_at WHERE internal_id > ? AND internal_id <= ? " +
                        "AND data_at IS NOT NULL"
                )
                .use { u ->
                    var from = 0L
                    while (from < last) {
                        val to = minOf(from + PORTION, last)
                        u.setLong(1, from)
                        u.setLong(2, to)
                        u.executeUpdate()
                        c.commit()
                        progress.advance(to - from)
                        from = to
                    }
                }
            progress.ended()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The greatest number of an item; 0 of none. */
    private fun lastNumber(c: Connection): Long =
        c.createStatement().use { s ->
            s.executeQuery("SELECT COALESCE(MAX(internal_id), 0) FROM item").use { r ->
                if (r.next()) r.getLong(1) else 0L
            }
        }

    private companion object {
        /** The numbers of the items dated and committed at a time. */
        const val PORTION = 10_000L
    }
}
