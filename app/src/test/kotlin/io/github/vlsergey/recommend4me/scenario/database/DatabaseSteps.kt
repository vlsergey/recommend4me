package io.github.vlsergey.recommend4me.scenario.database

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.api.model.DatabaseStatement
import io.github.vlsergey.recommend4me.api.model.DatabaseWritten
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A statement run on a database file while the application runs, and a query of what it wrote. */
class DatabaseSteps(private val queries: DatabaseQueries) {
    private var written: DatabaseWritten? = null

    @When("the statement {string} is run on {string}")
    fun run(sql: String, database: String) {
        written = queries.executeDatabase(DatabaseStatement(database, sql)).body!!
    }

    @Then("the statement wrote {long} rows")
    fun wrote(rows: Long) {
        assertNull(written!!.error)
        assertEquals(rows, written!!.rows)
    }

    @Then("the statement failed") fun failed() = assertNotNull(written!!.error)

    @Then("the query {string} of {string} answers {string}")
    fun answers(sql: String, database: String, value: String) {
        val rows = queries.queryDatabase(DatabaseQuery(database, sql)).body!!
        assertNull(rows.error)
        assertEquals(value, rows.rows.single().single())
    }

    @Then("the query {string} of {string} fails")
    fun queryFails(sql: String, database: String) =
        assertNotNull(queries.queryDatabase(DatabaseQuery(database, sql)).body!!.error)
}
