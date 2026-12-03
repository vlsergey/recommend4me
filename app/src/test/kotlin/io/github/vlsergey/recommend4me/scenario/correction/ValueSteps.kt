package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertTrue

/**
 * The user's word on the values of a work's facet, and the values found by a piece of their names: as a value to add to
 * a work, and in a filter of the list.
 */
class ValueSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val search: SearchController,
    private val filters: FiltersController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The user says the work has the value [key] of the [facet]; what follows of it done in the background. */
    @When("the user says the work {string} of {string} has the {string} {string}")
    fun says(work: String, source: String, facet: String, key: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(facet, added = true, key = key))
        background.run()
    }

    @Then("the values of the {string} of {string} found by {string} to add to a work include {string}")
    fun foundToAdd(facet: String, source: String, piece: String, key: String) {
        val found = search.listFacetValues(source, facet, piece, LIMIT).body!!.map { it.key }
        assertTrue(key in found, "$key among $found")
    }

    @Then("the filter of the {string} of {string} found by {string} lists {string}")
    fun foundInFilter(facet: String, type: String, piece: String, key: String) {
        val found = filters.listFilterValues(type, facet, piece, 0, LIMIT, null).body!!.propertyValues.map { it.key }
        assertTrue(key in found, "$key among $found")
    }

    private companion object {
        /** The values found asked for at most: every one the scenario's few works have. */
        const val LIMIT = 50
    }
}
