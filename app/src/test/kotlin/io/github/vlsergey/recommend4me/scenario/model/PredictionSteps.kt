package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The expectations of the works as the list shows them: every work of a site expected once the model of the grades is
 * fitted and the background has run, the works graded higher expected above those graded lower. The works of a site of
 * their own ([SITE]): no other scenario's works stand among them.
 */
class PredictionSteps(private val stores: Stores, private val items: ItemsController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** Every work of the [source], graded or not, as the list of the [type] shows it, by its number. */
    private fun listed(type: String, source: String): Map<Long, ItemSummary> {
        val page = items.page(type, ItemQuery(view = ItemView.ALL, sources = listOf(source), limit = LISTED))
        assertTrue(page.total <= LISTED, "${page.total} works of $source, more than a page")
        return page.items.associateBy { it.item }
    }

    @Then("every work of {string} of {string} shows an expectation")
    fun everyOne(source: String, type: String) {
        val listed = listed(type, source)
        assertTrue(listed.isNotEmpty(), "no work of $source listed")
        val missing = listed.values.filter { it.prediction == null }.map { it.title }
        assertEquals(emptyList(), missing, "the works of $source shown with no expectation")
    }

    /** Each of the works [above] expected higher than each of the works [below], by their keys on the site. */
    @Then("the works {string} of {string} of {string} are expected above the works {string}")
    fun above(above: String, source: String, type: String, below: String) {
        val listed = listed(type, source)
        fun expected(works: String) =
            works.split(", ").map { w ->
                assertNotNull(listed[idOf(source, w)]?.prediction, "the expectation of $w").score.toDouble()
            }
        val lowest = expected(above).min()
        val highest = expected(below).max()
        assertTrue(lowest > highest, "$above at $lowest at least, $below at $highest at most")
    }

    companion object {
        /** The site of the scenario's works. */
        const val SITE = "predictsite"

        /** The works of a page of the list read: every work of the scenario's site. */
        private const val LISTED = 200
    }
}
