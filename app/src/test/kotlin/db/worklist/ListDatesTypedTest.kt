package db.worklist

import io.github.vlsergey.recommend4me.database.DuckTables
import java.sql.DriverManager
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import org.duckdb.DuckDBConnection

/**
 * An index of the list of before, its dates kept as milliseconds, opened by this one: the dates of the items and those
 * set at once become the instants they counted, a mark of a number becomes a date and a word stays a word; a file of
 * dates typed is left as it is.
 */
class ListDatesTypedTest {

    @Test
    fun `the milliseconds of the index become the instants they counted, a word of a mark stays a word`() {
        (DriverManager.getConnection("jdbc:duckdb:") as DuckDBConnection).use { c ->
            DuckTables.run(
                c,
                "CREATE TABLE item (item_key VARCHAR(400) NOT NULL PRIMARY KEY, updated BIGINT NOT NULL, " +
                    "added BIGINT NOT NULL, title VARCHAR, item_text_fields_at BIGINT, work_predicting_done BIGINT);" +
                    "CREATE TABLE pending_date (item_key VARCHAR(400) NOT NULL PRIMARY KEY, content BIGINT NOT NULL);" +
                    "CREATE TABLE list_mark (name VARCHAR(400) NOT NULL PRIMARY KEY, content VARCHAR(400) NOT NULL);",
            )
            c.createStatement().use {
                it.execute(
                    "INSERT INTO item VALUES ('site:1', $UPDATED, $ADDED, 'one', $DONE, NULL), " +
                        "('site:2', $UPDATED, $ADDED, 'two', NULL, $DONE)"
                )
                it.execute("INSERT INTO list_mark VALUES ('required:WORK_PREDICTING:site', '$DONE'), ('enc', 'e5|x')")
            }
            ListDatesTyped.migrate(c, "test")
            val items = items(c)
            assertEquals(Instant.ofEpochMilli(UPDATED), items.getValue("site:1")[0])
            assertEquals(Instant.ofEpochMilli(ADDED), items.getValue("site:2")[1])
            assertEquals(Instant.ofEpochMilli(DONE), items.getValue("site:1")[2])
            assertEquals(null, items.getValue("site:1")[3])
            assertEquals(Instant.ofEpochMilli(DONE), items.getValue("site:2")[3])
            val marks = marks(c)
            assertEquals(null to Instant.ofEpochMilli(DONE), marks["required:WORK_PREDICTING:site"])
            assertEquals("e5|x" to null, marks["enc"])
            ListDatesTyped.migrate(c, "test")
            assertEquals(marks, marks(c), "a file of dates typed left as it is")
            // The migrations before it run on every opening too, on a file of dates typed as well
            c.createStatement().use {
                it.execute("INSERT INTO list_mark (name, content) VALUES ('fandomVectors:s:names', 'e5|1')")
            }
            listOf(StageMarksRequired, ListPlacesGone, ConsumerPlacesGone).forEach { it.migrate(c, "test") }
            assertEquals("e5" to null, marks(c)["fandomNames:s:encoder"])
        }
    }

    private fun items(c: DuckDBConnection): Map<String, List<Instant?>> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT item_key, updated, added, item_text_fields_at, work_predicting_done FROM item").use {
                buildMap { while (it.next()) put(it.getString(1), (2..5).map { i -> instant(it.getObject(i)) }) }
            }
        }

    private fun marks(c: DuckDBConnection): Map<String, Pair<String?, Instant?>> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT name, content, dated FROM list_mark").use {
                buildMap { while (it.next()) put(it.getString(1), it.getString(2) to instant(it.getObject(3))) }
            }
        }

    private fun instant(value: Any?): Instant? = (value as OffsetDateTime?)?.toInstant()

    private companion object {
        const val UPDATED = 1_765_800_000_123L
        const val ADDED = 1_600_000_000_000L
        const val DONE = 1_765_810_000_456L
    }
}
