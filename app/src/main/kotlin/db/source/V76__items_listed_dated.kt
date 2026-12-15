package db.source

import db.worklist.ListPlacesRead
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Path
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V76__items_listed_dated::class.java)

/**
 * THE ITEMS DATED AS THE INDEX OF THE LIST WROTE THEM (owner, 2026-12-15: "there must be no tasks of several anchors;
 * make it dates by the model of the data too"): an item keeps when its document of the list was last written
 * (`listed_at`, V75), and waits to be written anew since its change after it — or, never written, since its change or
 * its reading —, the writing taking those waiting longest first (V77). Of before, the index of the list of the source's
 * type kept where its writing stood among the changes of the source's items, in their order by their date and their
 * number ([list], read by [ListPlacesRead]): every item up to there is dated written as of its change, those after it,
 * and every item of a source the index kept no place of, wait. A portion of the items at a time, by their numbers, each
 * kept as it is done, how far told in the log, how many dated told at its end; done again from its start if broken off.
 */
@Suppress("ClassName")
class V76__items_listed_dated(private val list: Path, private val source: String) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val place = ListPlacesRead.of(list, "list:items:")["list:items:$source"]?.let(ListPlacesRead::place)
        val last = lastNumber(c)
        if (place != null && last > 0) dated(c, writtenUpTo(place), last)
        else log.info("{}: no place of the writing of the list kept: every item waits to be written", source)
    }

    /** The items up to the [writtenUp] place among their changes dated written as of their change, a portion a time. */
    private fun dated(c: Connection, writtenUp: String, last: Long) {
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress = LoggedProgress(log, "$source: the items dated as the list wrote them", last)
            var dated = 0L
            var from = 0L
            c.prepareStatement(
                    "UPDATE item SET listed_at = COALESCE(changed_at, updated_at) " +
                        "WHERE internal_id > ? AND internal_id <= ? AND ($writtenUp)"
                )
                .use { update ->
                    while (from < last) {
                        val to = minOf(from + PORTION, last)
                        update.setLong(1, from)
                        update.setLong(2, to)
                        dated += update.executeUpdate()
                        c.commit()
                        progress.advance(to - from)
                        from = to
                    }
                }
            progress.ended()
            log.info("{}: {} items dated written by the list, the rest wait", source, dated)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /**
     * The condition of the items the writing had written, standing after the item [place]'s number changed at its date
     * — of none, among the items of no date of change, which come first.
     */
    private fun writtenUpTo(place: Pair<String?, Long>): String {
        val (at, number) = place
        return if (at == null) "changed_at IS NULL AND internal_id <= $number"
        else {
            val date = "TIMESTAMP WITH TIME ZONE '$at'"
            "changed_at IS NULL OR changed_at < $date OR (changed_at = $date AND internal_id <= $number)"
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
        /** The items of a portion, by their numbers. */
        const val PORTION = 10_000L
    }
}
