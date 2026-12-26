package db.worklist

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.duckdb.DuckDBConnection

class CappedFormulaTest {
    @Test
    fun `old formula values change once while the original predictions survive`() {
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
            c.createStatement().use { s ->
                s.execute("CREATE TABLE list_mark (name VARCHAR PRIMARY KEY, content VARCHAR)")
                s.execute("CREATE TABLE item (id INT, prediction DOUBLE, interest DOUBLE, expected DOUBLE)")
                s.execute(
                    "INSERT INTO item VALUES (1, 21, 0.5, 10.5), (2, 8, 0.8, 6.4), (3, 15, NULL, 15), " +
                        "(4, -2, NULL, -2), (5, 12, 0.57, 6.84), (6, NULL, 0.9, NULL), (7, 10, 0.5, 5.02)"
                )
                CappedFormula.migrate(c, "test")
                s.executeQuery("SELECT expected FROM item ORDER BY id").use { rows ->
                    assertEquals(
                        listOf(5.0, 6.4, 10.0, 0.0, 5.7, null, 5.0),
                        buildList { while (rows.next()) add(rows.getObject(1) as Double?) },
                    )
                }
                s.execute("UPDATE item SET expected = 4.99 WHERE id = 1")
                CappedFormula.migrate(c, "test")
                s.executeQuery("SELECT prediction, interest, expected FROM item WHERE id = 1").use { rows ->
                    rows.next()
                    assertEquals(21.0, rows.getDouble(1))
                    assertEquals(0.5, rows.getDouble(2))
                    assertEquals(4.99, rows.getDouble(3))
                }
            }
        }
    }
}
