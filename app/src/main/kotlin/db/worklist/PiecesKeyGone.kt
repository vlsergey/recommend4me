package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(PiecesKeyGone::class.java)

/**
 * THE PROJECTION OF THE PIECES GONE FROM WHAT THE CHAPTERS AND THE TEXTS ARE ENCODED BY (owner, 2026-12-15: no index
 * larger than the text it indexes; the pieces made when a place is asked for, never kept): an index of before told
 * since when the chapters (`windowsBy:<encoding>`) and the texts (`vectorsBy:<encoding>`) were encoded by an encoding
 * naming the projection of their pieces (`|pieces:<key>`). Now no encoding names one: every such mark is kept under its
 * name without it, its date as it was — so the chapters and the texts encoded are not encoded again for a projection
 * that is no more. A file of no such mark is left as it is. Told in the log.
 */
object PiecesKeyGone : DuckMigration {

    override fun migrate(connection: DuckDBConnection, name: String) {
        connection.autoCommit = false
        try {
            val renamed =
                connection.createStatement().use { s ->
                    s.executeUpdate(
                        "INSERT INTO list_mark (name, content, dated) " +
                            "SELECT regexp_replace(name, '$PIECES', ''), content, dated FROM list_mark " +
                            "WHERE regexp_matches(name, '$PIECES') ON CONFLICT DO NOTHING"
                    )
                    s.executeUpdate("DELETE FROM list_mark WHERE regexp_matches(name, '$PIECES')")
                }
            connection.commit()
            if (renamed > 0) log.info("{}: the projection of the pieces gone from {} encodings told", name, renamed)
        } catch (e: java.sql.SQLException) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    /** The projection of the pieces in the name of an encoding. */
    private const val PIECES = "\\|pieces:[^|]*"
}
