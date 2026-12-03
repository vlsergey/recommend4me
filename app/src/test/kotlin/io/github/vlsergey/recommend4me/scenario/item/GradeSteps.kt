package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.source.Stores

/** The user's word on a work: its grade, the mark of interest. */
class GradeSteps(private val stores: Stores, private val grades: GradesController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @When("the user grades the work {string} of {string} {int}")
    fun graded(work: String, source: String, grade: Int) {
        grades.rateItem(source, idOf(source, work), RatingRequest(grade))
    }

    @When("the user marks the work {string} of {string} interesting")
    fun interesting(work: String, source: String) {
        grades.markInterest(source, idOf(source, work), InterestRequest(true))
    }
}
