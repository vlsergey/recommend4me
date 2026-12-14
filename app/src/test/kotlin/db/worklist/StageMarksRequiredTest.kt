package db.worklist

import io.github.vlsergey.recommend4me.database.DuckTables
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.duckdb.DuckDBConnection

/**
 * An index of the list of before, its stages kept by marks, passes and horizons, opened by this one: a stage marked at
 * nought — its models fitted anew — requires every work of its source done after the pass begun since, or now of none;
 * the rest goes, and a file of none is left as it is.
 */
class StageMarksRequiredTest {

    @Test
    fun `a stage marked at nought requires its works done after the pass begun since, and the marks go`() {
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
            DuckTables.run(
                c,
                "CREATE TABLE list_mark (name VARCHAR(400) NOT NULL PRIMARY KEY, content VARCHAR(400) NOT NULL);",
            )
            c.createStatement().use {
                it.execute(
                    "INSERT INTO list_mark VALUES ('mark:WORK_FIELD_FILLING:marked:ficbook', '0'), " +
                        "('mark:WORK_FIELD_FILLING:other:ficbook', '0'), " +
                        "('sweep:WORK_FIELD_FILLING:marked', '500'), ('sweep:WORK_FIELD_FILLING:other', '700'), " +
                        "('horizon:WORK_FIELD_FILLING:other:ficbook', '9'), " +
                        "('mark:WORK_FIELD_FILLING:other:ao3', '40'), ('mark:WORK_PREDICTING:other:ficbook', '0'), " +
                        "('list:works', '3|4')"
                )
            }
            val before = System.currentTimeMillis()
            StageMarksRequired.migrate(c, "test")
            val kept = read(c)
            assertEquals(
                setOf("list:works", "required:WORK_FIELD_FILLING:ficbook", "required:WORK_PREDICTING:ficbook"),
                kept.keys,
            )
            assertEquals("500", kept["required:WORK_FIELD_FILLING:ficbook"], "the earliest pass begun since")
            assertEquals(true, kept.getValue("required:WORK_PREDICTING:ficbook").toLong() >= before, "now, of none")
            StageMarksRequired.migrate(c, "test")
            assertEquals(kept, read(c), "a file of no mark of before left as it is")
        }
    }

    private fun read(c: DuckDBConnection): Map<String, String> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT name, content FROM list_mark").use {
                buildMap { while (it.next()) put(it.getString(1), it.getString(2)) }
            }
        }
}
