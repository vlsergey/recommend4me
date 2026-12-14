package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two items linked on the screen of a work are one work: a grade, a mark of interest and an answer of either are of
 * both, taken back of both; the link taken back leaves each what it had, each its own after. The form of a work one
 * through either of its items, what every site says standing above the field.
 */
class LinkSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val corrections: CorrectionsController,
    private val grades: GradesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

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
            InterestWords.levelOf("not interesting"),
            grades
                .markInterest(source, idOf(source, work), InterestRequest(InterestWords.levelOf("not interesting")))
                .body!!
                .interest,
        )

    @When("the user takes back the mark of interest of the work {string} of {string}")
    fun unmarks(work: String, source: String) {
        grades.unmarkInterest(source, idOf(source, work))
    }

    /** No value of any field of the work's screen marked by an answer of the user's. */
    @Then("the work {string} of {string} shows no answer of the user's")
    fun unanswered(work: String, source: String) {
        val facets = items.getItemFacets(source, idOf(source, work)).body!!
        assertTrue(facets.none { f -> f.propertyValues.any { it.corrected != null } }, "answers $facets")
    }

    /**
     * What every site of the work says of the field, above it, a row a site and its words by commas: through either
     * item of a work of two, the same.
     */
    @Then("above the {word} of the work {string} of {string} the sites say:")
    fun said(field: String, work: String, source: String, rows: DataTable) {
        val said = items.getItemFacets(source, idOf(source, work)).body!!.single { it.facet == field }.said.orEmpty()
        assertEquals<Map<String, String>>(
            rows.asLists().associate { (site, words) -> site.orEmpty() to words.orEmpty() },
            said.associate { s -> s.source to s.words.joinToString(", ") { it.name } },
        )
    }
}
