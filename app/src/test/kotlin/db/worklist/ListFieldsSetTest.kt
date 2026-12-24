package db.worklist

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.duckdb.DuckDBConnection
import org.jooq.SQLDialect
import org.jooq.impl.DSL

class ListFieldsSetTest {
    @Test
    fun `field answers replace mixed marks on every site item once and keep the stage dates`() {
        DriverManager.getConnection("jdbc:h2:mem:").use { h2 ->
            val db = DSL.using(h2, SQLDialect.H2)
            db.execute("CREATE TABLE site_work (source VARCHAR, item BIGINT, normalized BIGINT)")
            db.execute("CREATE TABLE work_facet_correction (work BIGINT)")
            db.execute("CREATE TABLE work_facet_complete (work BIGINT)")
            db.execute("INSERT INTO site_work VALUES ('a', 1, 1), ('a', 2, 2), ('a', 3, 3), ('b', 4, 3), ('b', 5, 4)")
            db.execute("INSERT INTO work_facet_correction VALUES (3), (3)")
            db.execute("INSERT INTO work_facet_complete VALUES (4)")
            val migration = ListFieldsSet(db)
            (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
                c.createStatement().use { s ->
                    s.execute(
                        "CREATE TABLE item (item_key VARCHAR PRIMARY KEY, graded BOOLEAN, " +
                            "marked BOOLEAN NOT NULL, work_field_filling_done BIGINT)"
                    )
                    s.execute("CREATE TABLE pending_values (item_key VARCHAR, marked BOOLEAN NOT NULL)")
                    s.execute(
                        "INSERT INTO item VALUES ('a/1', true, true, 11), ('a/2', false, true, 12), " +
                            "('a/3', false, true, 13), ('b/4', true, true, 14), ('b/5', false, false, 15)"
                    )
                    migration.migrate(c, "test")
                    db.execute("DELETE FROM work_facet_correction")
                    migration.migrate(c, "test")
                    s.executeQuery("SELECT item_key FROM item WHERE fields_set ORDER BY item_key").use { rows ->
                        assertEquals(
                            listOf("a/3", "b/4", "b/5"),
                            buildList { while (rows.next()) add(rows.getString(1)) },
                        )
                    }
                    s.executeQuery("SELECT sum(work_field_filling_done) FROM item WHERE graded").use { rows ->
                        rows.next()
                        assertEquals(25, rows.getInt(1))
                    }
                    s.executeQuery("SELECT 1 FROM information_schema.columns WHERE column_name = 'marked'").use { rows
                        ->
                        assertFalse(rows.next())
                    }
                }
            }
        }
    }
}
