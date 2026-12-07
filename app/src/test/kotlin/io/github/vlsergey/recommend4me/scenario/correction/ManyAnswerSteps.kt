package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.datatable.DataTable
import io.cucumber.datatable.DataTableTypeRegistry
import io.cucumber.datatable.DataTableTypeRegistryTableConverter
import io.cucumber.java.en.When
import java.util.Locale

/**
 * The user's answers on many works alike, as the screen of every work takes them one after another: the table of
 * [AnswerSteps], "#" in a cell the work's number from 1 to the count — the site's many works answered on alike.
 */
class ManyAnswerSteps(private val answers: AnswerSteps) {
    /** Every row answered on each of the works 1 to [count], in the order of the works, then of the rows. */
    @When("the user answers on {int} works of each of {string}:")
    fun answers(count: Int, source: String, rows: DataTable) {
        val cells = rows.cells()
        val header = cells.first()
        val many = (1..count).flatMap { k -> cells.drop(1).map { row -> row.map { it.orEmpty().replace("#", "$k") } } }
        answers.answers(source, DataTable.create(listOf(header) + many, CONVERTER))
    }

    private companion object {
        /** The table of the answers made as Cucumber makes one of the feature's: its rows read as maps. */
        val CONVERTER = DataTableTypeRegistryTableConverter(DataTableTypeRegistry(Locale.ENGLISH))
    }
}
