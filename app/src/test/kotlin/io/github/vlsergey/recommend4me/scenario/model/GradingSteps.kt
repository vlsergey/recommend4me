package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.scenario.item.InterestWords
import io.github.vlsergey.recommend4me.source.Stores

/**
 * The user's grades and marks of interest on many works of a site at once, as the cards of a list take them: a row of a
 * table the works it names — one, or several by commas —, their grade and their level of interest.
 */
class GradingSteps(private val stores: Stores, private val grades: GradesController) {
    /**
     * Every work of a row graded as its "grade" says — a grade, or "taken back" —, and marked as its "interest" says —
     * "interesting", "neutral", "not interesting", "taken back" —; a column the table has not, or a cell left empty, is
     * not touched.
     */
    @When("the user grades the works of {string}:")
    fun graded(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            row["work"]
                .orEmpty()
                .split(",")
                .map { it.trim() }
                .forEach { work ->
                    val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
                    when (val grade = row["grade"].orEmpty()) {
                        "" -> Unit
                        TAKEN_BACK -> grades.unrateItem(source, id, null)
                        else -> grades.rateItem(source, id, RatingRequest(grade.toInt()))
                    }
                    when (val interest = row["interest"].orEmpty()) {
                        "" -> Unit
                        TAKEN_BACK -> grades.unmarkInterest(source, id)
                        else -> grades.markInterest(source, id, InterestRequest(InterestWords.levelOf(interest)))
                    }
                }
        }

    private companion object {
        const val TAKEN_BACK = "taken back"
    }
}
