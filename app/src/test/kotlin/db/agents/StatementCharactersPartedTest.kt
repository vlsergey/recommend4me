package db.agents

import io.github.vlsergey.recommend4me.plugin.DictionariesBefore
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The values of the agents' statements the merges of V88 moved (Captain America's, 11, made Superman's, 10) back as the
 * backup taken before V88 keeps them, by the plugin's migration (V4); a statement found since stays as it is, and a
 * file the dictionaries of which V88 never ran on is left as it is.
 */
class StatementCharactersPartedTest {

    @Test
    fun `the statements' values of the characters are back as the backup before V88 has them`() {
        // The statement 3 found since
        file("before", "(1, 'secondary-characters'), (2, 'pairings'), (4, 'tags')").use { before ->
            file("now", "(1, 'secondary-characters'), (2, 'pairings'), (3, 'characters'), (4, 'tags')").use { now ->
                values(before, "(1, '11', 'Captain America never acts'), (2, '11|13', NULL)")
                values(now, "(1, '10', 'Captain America never acts'), (2, '10|13', NULL), (3, '10', NULL)")
                V4__statement_characters_parted().migrate(now, backup(before))
                assertEquals(
                    listOf(
                        listOf("1", "11", "Captain America never acts"),
                        listOf("2", "11|13", "null"),
                        listOf("3", "10", "null"),
                    ),
                    rows(now),
                )
            }
        }
    }

    @Test
    fun `a file V88 never ran on is left as it is`() {
        file("now", "(1, 'characters')").use { now ->
            values(now, "(1, '10', NULL)")
            V4__statement_characters_parted().migrate(now, backup(null))
            assertEquals(listOf(listOf("1", "10", "null")), rows(now))
        }
    }

    /** The dictionaries of which V88 ran with the plugin's file [before] backed up before it; never, of null. */
    private fun backup(before: Connection?) =
        object : DictionariesBefore {
            override fun characterOfOldKey(key: String): Long? = error("not read")

            override fun <T> backedUpBefore(version: String, name: String, read: (Connection) -> T): T? {
                assertEquals("88" to "agents", version to name)
                return before?.let(read)
            }
        }

    /** A plugin's file in memory of the tables the migration reads, of the [statements] (id, field). */
    private fun file(name: String, statements: String): Connection =
        DriverManager.getConnection("jdbc:h2:mem:$name-${System.nanoTime()}").also { c ->
            c.createStatement().use { s ->
                s.execute("CREATE TABLE work_statement (id BIGINT PRIMARY KEY, facet VARCHAR(100))")
                s.execute(
                    "CREATE TABLE work_statement_value (statement BIGINT, \"VALUE\" VARCHAR(500), why VARCHAR(1000))"
                )
                s.execute("INSERT INTO work_statement VALUES $statements")
            }
        }

    private fun values(c: Connection, rows: String) =
        c.createStatement().use { it.execute("INSERT INTO work_statement_value VALUES $rows") }

    private fun rows(c: Connection): List<List<String>> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT * FROM work_statement_value ORDER BY statement").use { r ->
                buildList { while (r.next()) add((1..r.metaData.columnCount).map { "${r.getObject(it)}" }) }
            }
        }
}
