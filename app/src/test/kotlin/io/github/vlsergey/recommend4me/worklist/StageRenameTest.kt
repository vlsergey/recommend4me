package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.DuckRenames
import io.github.vlsergey.recommend4me.database.DuckTables
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.duckdb.DuckDBConnection

/**
 * An index of the list of a version before, whose stages were named by what they make — the documents of the search
 * TEXTS, the expectations PREDICTED —, opened by this one: every stage's sweep of every item and its marks are the
 * renamed stage's, nothing of them done again.
 */
class StageRenameTest {
    private val before =
        """
        CREATE TABLE item (item_key VARCHAR NOT NULL PRIMARY KEY, predicted_done BIGINT, texts_done BIGINT);
        CREATE TABLE list_mark (name VARCHAR(400) NOT NULL PRIMARY KEY, content VARCHAR(400) NOT NULL);
        """
            .trimIndent()

    @Test
    fun `the stage's sweeps and marks of a file of before are kept under its new name`() {
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
            DuckTables.run(c, before)
            c.createStatement().use {
                it.execute("INSERT INTO item VALUES ('ficbook/1', 5, 7), ('ficbook/2', NULL, NULL)")
                it.execute(
                    "INSERT INTO list_mark VALUES ('mark:TEXTS:other:ficbook', '7'), ('sweep:TEXTS:marked', '3'), " +
                        "('horizon:TEXTS:other:ficbook', '9'), ('mark:PREDICTED:other:ficbook', '5')"
                )
            }
            val renamed = DuckRenames.done(c, ListIndexes.RENAMES, "test")
            assertEquals(
                listOf(
                    "item.predicted_done -> work_predicting_done",
                    "item.texts_done -> content_full_text_indexing_done",
                ),
                renamed,
            )
            val rows =
                c.createStatement().use { s ->
                    s.executeQuery(
                            "SELECT item_key, work_predicting_done, content_full_text_indexing_done FROM item " +
                                "ORDER BY item_key"
                        )
                        .use {
                            buildList {
                                while (it.next()) add(listOf(it.getString(1), it.getObject(2), it.getObject(3)))
                            }
                        }
                }
            assertEquals(listOf(listOf("ficbook/1", 5L, 7L), listOf("ficbook/2", null, null)), rows)
            val marks =
                c.createStatement().use { s ->
                    s.executeQuery("SELECT name FROM list_mark ORDER BY name").use {
                        buildList { while (it.next()) add(it.getString(1)) }
                    }
                }
            assertEquals(
                listOf(
                    "horizon:CONTENT_FULL_TEXT_INDEXING:other:ficbook",
                    "mark:CONTENT_FULL_TEXT_INDEXING:other:ficbook",
                    "mark:WORK_PREDICTING:other:ficbook",
                    "sweep:CONTENT_FULL_TEXT_INDEXING:marked",
                ),
                marks,
            )
            assertEquals(emptyList(), DuckRenames.done(c, ListIndexes.RENAMES, "test"), "renamed once")
        }
    }
}
