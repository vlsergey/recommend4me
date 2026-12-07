package io.github.vlsergey.recommend4me.scenario.database

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.api.model.DatabaseStatement
import io.github.vlsergey.recommend4me.api.model.DatabaseWritten
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * A statement run on a database file while the application runs, and a query of what it wrote; a table renamed by hand,
 * named back after the scenario.
 */
class DatabaseSteps(private val queries: DatabaseQueries) {
    private var written: DatabaseWritten? = null

    /** The tables the scenario renamed, by their database: named back after it. */
    private val renamed = ArrayList<Pair<String, String>>()

    @When("the statement {string} is run on {string}")
    fun run(sql: String, database: String) {
        written = queries.executeDatabase(DatabaseStatement(database, sql)).body!!
    }

    /** The table [table] of the [database] renamed by hand, as whoever fixes the data may: a reading of it fails. */
    @Given("the table {string} of {string} is renamed by hand")
    fun renamed(table: String, database: String) {
        run("ALTER TABLE $table RENAME TO ${table}_$ASIDE", database)
        assertNull(written!!.error)
        renamed += database to table
    }

    @After
    fun namedBack() {
        renamed.forEach { (database, table) -> run("ALTER TABLE ${table}_$ASIDE RENAME TO $table", database) }
        renamed.clear()
    }

    /** What the screen of the database tells of the last statement run: "<n> rows written", or "an error". */
    @Then("the screen of the database tells {string}")
    fun tells(told: String) {
        val written = written!!
        if (told == ERROR) assertNotNull(written.error)
        else {
            assertNull(written.error)
            assertEquals("${written.rows} rows written", told)
        }
    }

    @Then("the query {string} of {string} answers {string}")
    fun answers(sql: String, database: String, value: String) {
        val rows = queries.queryDatabase(DatabaseQuery(database, sql)).body!!
        assertNull(rows.error)
        assertEquals(value, rows.rows.single().single())
    }

    @Then("the query {string} of {string} fails")
    fun queryFails(sql: String, database: String) =
        assertNotNull(queries.queryDatabase(DatabaseQuery(database, sql)).body!!.error)

    private companion object {
        /** What a table renamed by hand is named with after its name. */
        const val ASIDE = "aside"

        /** What the screen tells of a statement that failed. */
        const val ERROR = "an error"
    }
}
