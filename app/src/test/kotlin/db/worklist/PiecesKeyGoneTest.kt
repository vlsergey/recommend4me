package db.worklist

import io.github.vlsergey.recommend4me.database.DuckTables
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.duckdb.DuckDBConnection

/**
 * An index of the list of before, its chapters and texts told encoded by encodings naming the projection of their
 * pieces, opened by this one: the marks kept under their names without it, their dates as they were; a file of none
 * left as it is.
 */
class PiecesKeyGoneTest {

    @Test
    fun `the encodings told lose the projection of the pieces, their dates kept`() {
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
            DuckTables.run(
                c,
                "CREATE TABLE list_mark (name VARCHAR(400) NOT NULL PRIMARY KEY, content VARCHAR(400), " +
                    "dated TIMESTAMP WITH TIME ZONE);",
            )
            c.createStatement().use {
                it.execute(
                    "INSERT INTO list_mark VALUES " +
                        "('windowsBy:bge|pieces:p1|fullText:c1', NULL, to_timestamp(100)), " +
                        "('vectorsBy:bge|whole|pieces:p1', NULL, to_timestamp(200)), " +
                        "('windows', NULL, to_timestamp(100)), ('list:works', '3|4', NULL)"
                )
            }
            PiecesKeyGone.migrate(c, "test")
            val kept = read(c)
            assertEquals(
                mapOf(
                    "windowsBy:bge|fullText:c1" to "100",
                    "vectorsBy:bge|whole" to "200",
                    "windows" to "100",
                    "list:works" to null,
                ),
                kept,
            )
            PiecesKeyGone.migrate(c, "test")
            assertEquals(kept, read(c), "a file of no such mark left as it is")
        }
    }

    private fun read(c: DuckDBConnection): Map<String, String?> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT name, CAST(epoch(dated) AS BIGINT) FROM list_mark").use {
                buildMap { while (it.next()) put(it.getString(1), it.getString(2)) }
            }
        }
}
