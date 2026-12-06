package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The user's word on a work: its grade, the mark of interest; and the work as the list shows it of them. */
class GradeSteps(
    private val siteWorks: SiteWorkSteps,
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

    /** The works [works], comma-separated, each graded [grade]. */
    @When("the user grades the works {string} of {string} {int}")
    fun gradedAll(works: String, source: String, grade: Int) =
        works.split(", ").forEach { grades.rateItem(source, idOf(source, it), RatingRequest(grade)) }

    /**
     * The grades of the works [works], comma-separated, taken back, as a grade pressed again on the screen of a work.
     */
    @When("the user takes back the grades of the works {string} of {string}")
    fun ungraded(works: String, source: String) =
        works.split(", ").forEach { grades.unrateItem(source, idOf(source, it), null) }

    /** The site's page of the work, its title as it is, tells a new release of it: the release a grade is of. */
    @When("the site {string} gives the work {string} at the version {string}")
    fun released(source: String, work: String, version: String) {
        val title = stores.source(source)!!.items.find(idOf(source, work))!!.title
        siteWorks.send(source, mapOf("work" to work, "title" to title, "annotation" to "A tale", "version" to version))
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

    /**
     * The graded works of the list of the [type] by their chance of interest begin with the work, interesting for sure
     * as its mark says, of no prediction — of no model, nor its chance of interest.
     */
    @Then("the graded works of {string} by interest begin with the work {string} of {string}, of no prediction")
    fun firstByInterest(type: String, work: String, source: String) {
        val page = items.page(type, ItemQuery(view = ItemView.RATED, sort = ItemSort.INTEREST, limit = LISTED))
        val first = assertNotNull(page.items.firstOrNull(), "a graded work listed")
        assertEquals(
            listOf<Any?>(source, idOf(source, work), null, null),
            listOf(first.source, first.item, first.prediction, first.interestChance),
        )
    }

    private companion object {
        /** The works of a page of the list read: every graded work of the scenarios' type. */
        const val LISTED = 200
    }
}
