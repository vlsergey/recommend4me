package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/** The user's word on a work: its grade, the mark of interest. */
class GradeSteps(
    private val stores: Stores,
    private val grades: GradesController,
    private val captures: CaptureController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @When("the user grades the work {string} of {string} {int}")
    fun graded(work: String, source: String, grade: Int) {
        grades.rateItem(source, idOf(source, work), RatingRequest(grade))
    }

    /** The site's page of the work, its title as it is, tells a new release of it: the release a grade is of. */
    @When("the site {string} gives the work {string} at the version {string}")
    fun released(source: String, work: String, version: String) {
        val title = stores.source(source)!!.items.find(idOf(source, work))!!.title
        val page = "$work|$title||A tale|||||$version"
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", page))
        background.run()
    }

    @Then("the work {string} of {string} is graded {int}, of the version {string} {int}")
    fun gradedOfVersions(work: String, source: String, grade: Int, version: String, previous: Int) {
        val summary = items.getItem(source, idOf(source, work)).body!!.summary
        assertEquals(grade, summary.grade)
        assertEquals(previous, summary.previousGrade)
        assertEquals(version, summary.previousGradeVersion)
    }

    @When("the user marks the work {string} of {string} interesting")
    fun interesting(work: String, source: String) {
        grades.markInterest(source, idOf(source, work), InterestRequest(true))
    }
}
