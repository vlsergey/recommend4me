package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ListPlacesGone::class.java)

/**
 * THE PLACES OF THE WRITING OF THE LIST GONE (owner, 2026-12-15: "there must be no tasks of several anchors"): an index
 * of the list of before kept where its writing stood among the changes of every source's items, of the normalized works
 * and of the dictionaries, and up to when its documents held them; now every item and work keeps when its document was
 * written, and every change of the dictionaries waits in their journal till it is applied — the migrations of their
 * files read the places as they were ([ListPlacesRead]) before the application opens this one. A file of no such mark
 * is left as it is. Told in the log.
 */
object ListPlacesGone : DuckMigration {

    override fun migrate(connection: DuckDBConnection, name: String) {
        val gone =
            connection.createStatement().use {
                it.executeUpdate("DELETE FROM list_mark WHERE regexp_matches(name, '$OLD')")
            }
        if (gone > 0) log.info("{}: the places of its writing among the changes gone: {} marks", name, gone)
    }

    /** The marks of the places: of the items of a source, of the works, of the dictionaries. */
    private const val OLD = "^list:(items:|written:|works$|worksWritten$|dictionary)"
}
