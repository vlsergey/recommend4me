package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ConsumerPlacesGone::class.java)

/**
 * THE PLACES OF THE MANNERS AND OF THE VECTORS OF THE FANDOMS' NAMES GONE (owner, 2026-12-15: "there must be no tasks
 * of several anchors; make it dates by the model of the data too"): an index of the list of before kept where the
 * making of the manners of the authors and of the series stood among the changes of their lists of works, and where the
 * encoding of a site's fandoms' names and descriptions stood among their changes, with the encoder it read for; now
 * every author and series keeps when its manner was made, every name and description when it was encoded — the
 * migrations of their files read the places as they were ([ListPlacesRead]) before the application opens this one. The
 * encoder a site's fandoms were encoded by stays, under a name of its own (`fandomNames:<site>:encoder`). A file of no
 * such mark is left as it is. Told in the log.
 */
object ConsumerPlacesGone : DuckMigration {

    override fun migrate(connection: DuckDBConnection, name: String) {
        val kept =
            connection.createStatement().use {
                it.executeUpdate(
                    "INSERT INTO list_mark (name, content) " +
                        "SELECT 'fandomNames:' || regexp_extract(name, '$NAMES', 1) || ':encoder', " +
                        "split_part(content, '|', 1) FROM list_mark WHERE regexp_matches(name, '$NAMES') " +
                        "ON CONFLICT DO NOTHING"
                )
            }
        val gone =
            connection.createStatement().use {
                it.executeUpdate("DELETE FROM list_mark WHERE regexp_matches(name, '$OLD')")
            }
        if (gone > 0) log.info("{}: the places of the manners and of the fandoms' names gone: {} marks", name, gone)
        if (kept > 0) log.info("{}: the encoders of {} sites' fandoms' names kept", name, kept)
    }

    /** The place of the encoding of the names of a site's fandoms, the site its group. */
    private const val NAMES = "^fandomVectors:(.+):names$"

    /**
     * The marks of the places: of the manners of the authors and the series, of the fandoms' names and descriptions.
     */
    private const val OLD = "^(groupManners:|fandomVectors:)"
}
