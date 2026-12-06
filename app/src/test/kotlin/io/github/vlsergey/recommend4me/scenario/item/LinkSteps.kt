package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two items linked on the screen of a work are one work: a grade, a mark of interest and an answer of either are of
 * both, taken back of both; the link taken back leaves each what it had, each its own after. And what the screen of a
 * work shows of the user's word: its grade, its mark of interest, the answers on its fields. The cover of a work its
 * own item's, else another site's, the pictures of a site's page its own; the form of a work one through either of its
 * items, what every site says standing above the field.
 */
class LinkSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val corrections: CorrectionsController,
    private val grades: GradesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun summary(source: String, work: String) = items.getItem(source, idOf(source, work)).body!!.summary

    @When("the user links the work {string} of {string} to the work {string} of {string}")
    fun links(work: String, source: String, other: String, otherSource: String) {
        corrections.linkItem(source, idOf(source, work), ItemRef(otherSource, idOf(otherSource, other)))
    }

    @When("the user unlinks the work {string} of {string} from the work {string} of {string}")
    fun unlinks(work: String, source: String, other: String, otherSource: String) {
        corrections.unlinkItem(source, idOf(source, work), otherSource, idOf(otherSource, other))
    }

    /** Marked not interesting, the request answers so. */
    @When("the user marks the work {string} of {string} not interesting")
    fun notInterestingMarked(work: String, source: String) =
        assertEquals(
            false,
            grades.markInterest(source, idOf(source, work), InterestRequest(false)).body!!.interest,
        )

    @When("the user takes back the mark of interest of the work {string} of {string}")
    fun unmarks(work: String, source: String) {
        grades.unmarkInterest(source, idOf(source, work))
    }

    @Then("the work {string} of {string} is shown answered on of no field")
    fun unanswered(work: String, source: String) {
        val facets = items.getItem(source, idOf(source, work)).body!!.allFacets
        assertTrue(facets.none { f -> f.propertyValues.any { it.corrected != null } }, "answers $facets")
    }

    private fun tagsOf(source: String, work: String) =
        items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == Books.TAGS.key }

    /** What the site [site] says of the work's tags, above the field: its words. */
    @Then("above the tags of the work {string} of {string} the site {string} says {string}")
    fun said(work: String, source: String, site: String, words: String) =
        assertEquals(
            words.split(", "),
            tagsOf(source, work).said.orEmpty().single { it.source == site }.words.map { it.name },
        )

    @Then("the tags of the work {string} of {string} are as of the work {string} of {string}, said alike above them")
    fun sameForm(work: String, source: String, other: String, otherSource: String) {
        val (one, two) = tagsOf(source, work) to tagsOf(otherSource, other)
        assertEquals(one.said, two.said)
        assertEquals(
            one.propertyValues.map { it.key to it.fromSite }.toSet(),
            two.propertyValues.map { it.key to it.fromSite }.toSet(),
        )
    }
}
