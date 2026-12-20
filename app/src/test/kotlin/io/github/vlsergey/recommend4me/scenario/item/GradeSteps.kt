package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The user's word on a work: its grade, the mark of interest; and the work as the list shows it of them. */
class GradeSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val grades: GradesController,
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
        val title = items.getItem(source, idOf(source, work)).body!!.summary.title
        siteWorks.send(source, mapOf("work" to work, "title" to title, "annotation" to "A tale", "version" to version))
        background.run()
    }

    @When("the site {string} updates the work {string} without changing version {string}")
    fun updated(source: String, work: String, version: String) {
        siteWorks.send(source, mapOf("work" to work, "version" to version, "updated" to Instant.now().toString()))
        background.run()
    }

    @Then("the work {string} of {string} has grade {int} and appears in the views {string}")
    fun gradeViews(work: String, source: String, grade: Int, views: String) {
        val id = idOf(source, work)
        val summary = items.getItem(source, id).body!!.summary
        val expected = views.split(", ").map(ItemView::valueOf).toSet()
        assertEquals(grade.takeIf { it > 0 }, summary.grade)
        assertEquals(ItemView.UPDATED_AFTER_RATING in expected, summary.updatedAfterRating)
        val listed =
            ItemView.entries.filter { view ->
                val query = ItemQuery(view = view, sources = listOf(source), limit = LISTED)
                items.page(stores.typeOf(source).id, query).items.any { it.source == source && it.item == id }
            }
        assertEquals(expected, listed.toSet())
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
        grades.markInterest(source, idOf(source, work), InterestRequest(InterestWords.levelOf("interesting")))
    }

    /**
     * The graded works of the list of the [type] by their interest begin with the work, interesting for sure as its
     * mark says, of no prediction — of no model, nor its interest by the model.
     */
    @Then("the graded works of {string} by interest begin with the work {string} of {string}, of no prediction")
    fun firstByInterest(type: String, work: String, source: String) {
        val page = items.page(type, ItemQuery(view = ItemView.RATED, sort = ItemSort.INTEREST, limit = LISTED))
        val first = assertNotNull(page.items.firstOrNull(), "a graded work listed")
        assertEquals(
            listOf<Any?>(source, idOf(source, work), null, null),
            listOf(first.source, first.item, first.prediction, first.modelInterest),
        )
    }

    /**
     * The graded works of the [source] in the list of the [type] by their interest, each named by the user's mark of it
     * on its screen, the marks alike one after another told once: the order of the levels as the interest the list
     * sorts by places them.
     */
    @Then("the graded works of {string} of {string} by interest stand by their marks: {string}")
    fun byInterest(type: String, source: String, marks: String) {
        val query = ItemQuery(view = ItemView.RATED, sort = ItemSort.INTEREST, sources = listOf(source), limit = LISTED)
        val page = items.page(type, query)
        // The list's cards are of the index alone: the user's mark of each as the screen of the work shows it
        val shown =
            page.items.map { InterestWords.wordOf(items.getItem(it.source, it.item).body!!.summary.interest, "none") }
        assertEquals(marks, shown.filterIndexed { i, w -> i == 0 || shown[i - 1] != w }.joinToString(", "))
    }

    private companion object {
        /** The works of a page of the list read: every graded work of the scenarios' type. */
        const val LISTED = 200
    }
}
