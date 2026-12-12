package db.source

import io.github.vlsergey.recommend4me.capture.CapturedHtml
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V61__pages_out_of_database::class.java)

/**
 * THE HTML OF THE PAGES KEPT MOVED OUT OF THE DATABASE into the store of the source's parts ([CapturedHtml], owner,
 * 2026-12-05: "and the HTML pages there too"), once, before the next migration drops its column (V62): every page's
 * HTML, gzipped as the database kept it, written as it is by its address, the rows staying — what the pages are chosen
 * by. Done again from its start if broken off, it writes the same again; the store's log is not waited for to reach the
 * disk — a page lost so by a crash of the system is the site's to give again. A pass over the pages in the order of
 * their addresses, how far told in the log. A migration of the application's own code, given the store it writes to
 * ([io.github.vlsergey.recommend4me.database.Database]).
 */
@Suppress("ClassName")
class V61__pages_out_of_database(private val stored: Lazy<CapturedHtml>) : BaseJavaMigration() {
    /** The store, opened as the migration runs: a file of no pages to move opens it not at its start. */
    private val html
        get() = stored.value

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val total =
            c.createStatement().use { s ->
                s.executeQuery("SELECT COUNT(*) FROM captured_page").use { r ->
                    r.next()
                    r.getLong(1)
                }
            }
        val progress = LoggedProgress(log, "the pages' HTML moved out", total)
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT url, html FROM captured_page ORDER BY url").use { r ->
                while (r.next()) {
                    html.put(r.getString(1), GzippedPages.gunzip(r.getBytes(2)))
                    progress.advance()
                }
            }
        }
        progress.ended()
    }

    private companion object {
        /** The pages streamed from the database at a time: memory, not meaning. */
        const val STREAMED = 100
    }
}
