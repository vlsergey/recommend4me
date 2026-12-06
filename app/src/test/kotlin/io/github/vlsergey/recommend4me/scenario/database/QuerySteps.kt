package io.github.vlsergey.recommend4me.scenario.database

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.api.model.DatabaseRows
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The database files read while the application runs: every file it holds open listed, one query asked of one — its
 * columns and its rows as text, at most the limit —, nothing written by it.
 */
class QuerySteps(private val queries: DatabaseQueries, private val databases: Databases) {
    /** What the last query asked answered. */
    private var answered: DatabaseRows? = null

    /** What the queries the scenario noted answered, by their database and text. */
    private val noted = HashMap<Pair<String, String>, List<List<String?>>>()

    private fun ask(sql: String, database: String, limit: Int? = null) =
        queries.queryDatabase(DatabaseQuery(database, sql, limit)).body!!

    private fun listed() = queries.listDatabases().body!!

    @Then("the files listed include {string}")
    fun listedInclude(names: String) {
        val listed = listed()
        assertTrue(names.split(", ").all { it in listed }, listed.toString())
    }

    @Then("the files listed include a source's and a type's model")
    fun listedSourceAndModel() {
        val listed = listed()
        assertTrue(listed.any { it.endsWith("/source") } && listed.any { it.endsWith("/model") }, listed.toString())
    }

    @When("the query {string} of {string} is asked")
    fun asked(sql: String, database: String) {
        answered = ask(sql, database)
    }

    @When("the query {string} of {string} is asked, at most {int} rows")
    fun askedAtMost(sql: String, database: String, limit: Int) {
        answered = ask(sql, database, limit)
    }

    /** The columns the last query answered, and its one row; "null" of a value of none. */
    @Then("it answers the columns {string} and the one row {string}")
    fun oneRow(columns: String, row: String) {
        val rows = answered!!
        assertNull(rows.error)
        assertEquals(columns.split(", "), rows.columns)
        assertEquals(listOf(row.split(", ").map { it.takeUnless { v -> v == "null" } }), rows.rows)
    }

    @Then("it answers the columns {string}")
    fun columns(columns: String) {
        assertNull(answered!!.error)
        assertEquals(columns.split(", "), answered!!.columns)
    }

    @Then("it answers the rows {string}, cut at the limit") fun cut(rows: String) = rowsOf(rows, truncated = true)

    @Then("it answers the rows {string}, whole") fun whole(rows: String) = rowsOf(rows, truncated = false)

    private fun rowsOf(rows: String, truncated: Boolean) {
        assertEquals(rows.split(", "), answered!!.rows.map { it.single() })
        assertEquals(truncated, answered!!.truncated)
    }

    @Then("it is refused") fun refused() = assertNotNull(answered!!.error)

    /** H2 keeps a statement's time on its session: the pool's next one asking gets it with none. */
    @Then("the next session the pool of {string} gives has no time limit")
    fun noTimeLimit(database: String) {
        assertEquals("dictionaries", database)
        val left = databases.dictionaries.dsl.connectionResult { c -> c.createStatement().use { it.queryTimeout } }
        assertEquals(0, left)
    }

    @When("what the query {string} of {string} answers is noted")
    fun note(sql: String, database: String) {
        noted[database to sql] = ask(sql, database).rows
    }

    @Then("the query {string} of {string} answers as noted")
    fun asNoted(sql: String, database: String) = assertEquals(noted.getValue(database to sql), ask(sql, database).rows)

    @Then("a query of {string} is refused: no such file")
    fun noSuchFile(database: String) = assertNotFound(Refusal.NO_SUCH_DATABASE) { ask("SELECT 1", database) }
}
