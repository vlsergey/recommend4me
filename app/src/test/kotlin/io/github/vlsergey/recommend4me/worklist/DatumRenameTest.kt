package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.DuckRenames
import io.github.vlsergey.recommend4me.database.DuckTables
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.duckdb.DuckDBConnection

/**
 * An index of the list of a version before, whose kinds of data of a work were named by one word — DATA, ANSWERS —,
 * opened by this one: the date of every kind of every item is the renamed kind's, no stage taking the items again.
 */
class DatumRenameTest {
    private val before =
        """
        CREATE TABLE item (item_key VARCHAR NOT NULL PRIMARY KEY, data_at BIGINT, answers_at BIGINT);
        CREATE TABLE list_mark (name VARCHAR(400) NOT NULL PRIMARY KEY, content VARCHAR(400) NOT NULL);
        """
            .trimIndent()

    @Test
    fun `the dates of the kinds of data of a file of before are kept under their new names`() {
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
            DuckTables.run(c, before)
            c.createStatement().use {
                it.execute("INSERT INTO item VALUES ('ficbook/1', 5, 7), ('ficbook/2', 3, NULL)")
            }
            val renamed = DuckRenames.done(c, ListIndexes.RENAMES, "test")
            assertEquals(
                listOf("item.data_at -> item_other_fields_at", "item.answers_at -> user_value_answers_at"),
                renamed,
            )
            val rows =
                c.createStatement().use { s ->
                    s.executeQuery(
                            "SELECT item_key, item_other_fields_at, user_value_answers_at FROM item ORDER BY item_key"
                        )
                        .use {
                            buildList {
                                while (it.next()) add(listOf(it.getString(1), it.getObject(2), it.getObject(3)))
                            }
                        }
                }
            assertEquals(listOf(listOf("ficbook/1", 5L, 7L), listOf("ficbook/2", 3L, null)), rows)
            assertEquals(emptyList(), DuckRenames.done(c, ListIndexes.RENAMES, "test"), "renamed once")
        }
    }
}
