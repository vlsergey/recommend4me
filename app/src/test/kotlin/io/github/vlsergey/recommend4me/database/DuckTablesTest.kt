package io.github.vlsergey.recommend4me.database

import java.sql.DriverManager
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.duckdb.DuckDBConnection
import org.junit.jupiter.api.Test

/**
 * A file of DuckDB whose tables differ from its script's only by columns it adds, of no NOT NULL, or takes away, and by
 * tables it makes no more, is reshaped in place, its rows kept; of tables other otherwise, not: it is made anew.
 */
class DuckTablesTest {
    private val narrow =
        """
        CREATE TABLE item (
            item_key VARCHAR NOT NULL PRIMARY KEY,
            data_at BIGINT,
            fields_done BIGINT
        );
        CREATE INDEX item_data ON item (data_at);
        CREATE TABLE mark (name VARCHAR NOT NULL);
        CREATE TABLE item_vector (item_key VARCHAR NOT NULL, vec BLOB NOT NULL);
        CREATE INDEX item_vector_key ON item_vector (item_key);
        """
            .trimIndent()

    private fun opened(): DuckDBConnection =
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).apply {
            DuckTables.run(this, narrow)
            createStatement().use { it.execute("INSERT INTO item VALUES ('a', 1, 2), ('b', 3, NULL)") }
        }

    @Test
    fun `columns added that may be null widen the table in place, its rows and keys kept`() {
        val wide = narrow.replace("data_at BIGINT,", "data_at BIGINT,\n    groups_at BIGINT,")
        opened().use { c ->
            assertEquals(listOf("item"), DuckReshaping.reshaped(c, wide))
            assertEquals(DuckTables.ofScript(wide), DuckTables.of(c))
            val rows =
                c.createStatement().use { s ->
                    s.executeQuery("SELECT item_key, data_at, groups_at, fields_done FROM item ORDER BY item_key").use {
                        buildList {
                            while (it.next()) add(
                                listOf(it.getString(1), it.getObject(2), it.getObject(3), it.getObject(4))
                            )
                        }
                    }
                }
            assertEquals(listOf(listOf("a", 1L, null, 2L), listOf("b", 3L, null, null)), rows)
        }
    }

    @Test
    fun `a column and a table taken away go, the rows of the rest kept`() {
        val narrower =
            narrow
                .replace("    data_at BIGINT,\n", "")
                .replace("CREATE INDEX item_data ON item (data_at);\n", "")
                .substringBefore("CREATE TABLE item_vector")
        opened().use { c ->
            assertEquals(listOf("item", "item_vector"), DuckReshaping.reshaped(c, narrower))
            assertEquals(DuckTables.ofScript(narrower), DuckTables.of(c))
            val rows =
                c.createStatement().use { s ->
                    s.executeQuery("SELECT item_key, fields_done FROM item ORDER BY item_key").use {
                        buildList { while (it.next()) add(listOf(it.getString(1), it.getObject(2))) }
                    }
                }
            assertEquals(listOf(listOf("a", 2L), listOf("b", null)), rows)
        }
    }

    @Test
    fun `a column of NOT NULL added, a table added, or a column of another type, is no reshaping`() {
        opened().use { c ->
            assertNull(
                DuckReshaping.reshaped(c, narrow.replace("data_at BIGINT,", "data_at BIGINT,\n    w INT NOT NULL,"))
            )
            assertNull(DuckReshaping.reshaped(c, narrow + "\nCREATE TABLE other (name VARCHAR NOT NULL);"))
            assertNull(DuckReshaping.reshaped(c, narrow.replace("data_at BIGINT,", "data_at VARCHAR,")))
            assertNull(DuckReshaping.reshaped(c, narrow), "of the same tables nothing to reshape")
            assertEquals(DuckTables.ofScript(narrow), DuckTables.of(c))
        }
    }
}
