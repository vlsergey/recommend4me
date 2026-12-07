package io.github.vlsergey.recommend4me.scenario.database

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The database files read while the application runs, as the screen of the database shows them: every file it holds
 * open listed, one query asked of one — its columns and its rows as text, at most the limit —, nothing written by it.
 */
class QuerySteps(private val queries: DatabaseQueries, private val databases: Databases) {
    private fun ask(sql: String, database: String, limit: Int? = null) =
        queries.queryDatabase(DatabaseQuery(database, sql, limit)).body!!

    /**
     * The files the screen lists, a row a file — a name begun by a star any file of the end that follows — and whether
     * it is listed: one not listed refused as a query asks of it, no such file.
     */
    @Then("the screen of the database lists the files:")
    fun listed(rows: DataTable) {
        val listed = queries.listDatabases().body!!
        rows.asMaps().forEach { row ->
            val file = row.getValue("file")!!
            val found = listed.any { if (file.startsWith("*")) it.endsWith(file.drop(1)) else it == file }
            assertEquals(row["listed"] == "yes", found, "$file among $listed")
            if (!found) assertNotFound(Refusal.NO_SUCH_DATABASE) { ask("SELECT 1", file) }
        }
    }

    /**
     * The query asked, at most the rows given if it says so, answers the columns of the table's first row and the rows
     * of the rest, as text — "null" of a value of none —, cut at the limit or whole as it says.
     */
    @Then("^the query \"([^\"]*)\" of \"([^\"]*)\"(?:, at most (\\d+) rows,)? answers( cut at the limit)?:$")
    fun answers(sql: String, database: String, limit: String?, cut: String?, rows: DataTable) {
        val answered = ask(sql, database, limit?.toInt())
        assertNull(answered.error)
        assertEquals(rows.asLists().first(), answered.columns)
        val expected = rows.asLists().drop(1).map { row -> row.map { it.takeUnless { v -> v == "null" } } }
        assertEquals(expected, answered.rows)
        assertEquals(cut != null, answered.truncated)
    }

    /**
     * Every query of the table refused — a statement that is no query —, the rows of its table, or its absence, as they
     * were before it was asked.
     */
    @Then("the database refuses the queries, nothing written:")
    fun refused(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val database = row.getValue("file")!!
            val table = row["table"]
            val before = table?.let { counted(it, database) }
            assertNotNull(ask(row.getValue("query")!!, database).error, "${row["query"]} refused")
            if (table != null) assertEquals(before, counted(table, database), "the rows of $table")
        }

    /** The rows of the [table] counted, or false of a table that is not there. */
    private fun counted(table: String, database: String): Any {
        val answered = ask("SELECT count(*) FROM $table", database)
        return if (answered.error != null) false else answered.rows
    }

    /** H2 keeps a statement's time on its session: the pool's next one asking gets it with none. */
    @Then("the next session the pool of {string} gives has no time limit")
    fun noTimeLimit(database: String) {
        assertEquals("dictionaries", database)
        val left = databases.dictionaries.dsl.connectionResult { c -> c.createStatement().use { it.queryTimeout } }
        assertEquals(0, left)
    }
}
