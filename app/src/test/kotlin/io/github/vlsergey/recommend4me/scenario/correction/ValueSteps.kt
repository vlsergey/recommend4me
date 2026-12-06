package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.pairing.PairingsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The user's word on a work's values, as the field of a value to add takes it: a value found by a piece of its name,
 * one added by its name — a name the dictionary has not made up, of a facet of the dictionary's entries alone refused —
 * or picked by its key; a pairing as its screen tells it; the values found by a piece of their names in a filter of the
 * list.
 */
class ValueSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val search: SearchController,
    private val marking: MarkingController,
    private val pairings: PairingsController,
    private val filters: FiltersController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @When("the user adds to the work {string} of {string} the {string} named {string}")
    fun addedByName(work: String, source: String, facet: String, name: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(facet = facet, added = true, name = name))
    }

    @When("the user adds to the work {string} of {string} the {string} {string}")
    fun addedByKey(work: String, source: String, facet: String, key: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(facet = facet, added = true, key = key))
    }

    @Then("adding to the work {string} of {string} the {string} named {string} is refused, no value of the dictionary")
    fun refused(work: String, source: String, facet: String, name: String) {
        val named = FacetCorrection(facet = facet, added = true, name = name)
        val refused = assertFailsWith<Refused> { corrections.correctFacet(source, idOf(source, work), named) }
        assertEquals(Refusal.NOT_IN_DICTIONARY, refused.refusal)
    }

    /** A site's field is the site's word: not answered on, the refusal worded by its key and the field's. */
    @Then("saying the work {string} of {string} has the {string} {string} is refused: the site's field {string}")
    fun siteField(work: String, source: String, facet: String, key: String, field: String) {
        val answer = FacetCorrection(facet = facet, added = true, key = key)
        val refused = assertFailsWith<Refused> { corrections.correctFacet(source, idOf(source, work), answer) }
        assertEquals(Refusal.SITE_FIELD to mapOf("field" to field), refused.refusal to refused.params)
        assertEquals(
            "standard:error.siteField",
            refused.refusal.problem(refused.status, refused.message!!, refused.params).properties!!["code"],
        )
    }

    /** A field the work has not: refused, by the key of its words, filled with what was asked. */
    @Then("saying the work {string} of {string} has the {string} {string} is refused by the words {string}")
    fun noField(work: String, source: String, facet: String, key: String, words: String) {
        val answer = FacetCorrection(facet = facet, added = true, key = key)
        val refused = assertFailsWith<Refused> { corrections.correctFacet(source, idOf(source, work), answer) }
        assertEquals(words to mapOf("field" to facet), refused.refusal.key to refused.params)
    }

    /** The values of the facet found by a piece of their names, as the field of a value to add lists them. */
    @Then("the {string} of {string} found by {string} are {string} of {int} work(s)")
    fun found(facet: String, source: String, piece: String, name: String, works: Int) {
        val found = search.listFacetValues(source, facet, piece, LIMIT).body!!
        assertEquals(listOf(name to works), found.map { it.name to it.items }, "$found")
    }

    @When("the user says it is not clear whether the work {string} of {string} has the pairing {string}")
    fun unclear(work: String, source: String, pairing: String) {
        val unclear = MarkAnswer(source, idOf(source, work), UniverseFacets.PAIRINGS, pairing, MarkVerdict.UNKNOWN)
        marking.answerMarking(unclear)
    }

    @Then("the pairing {string} is named {string}, said of {int} works and not clear of {int}")
    fun pairing(key: String, name: String, yes: Int, unknown: Int) {
        val pairing = pairings.getPairing(key).body!!
        assertEquals(listOf<Any>(name, yes, unknown), listOf(pairing.name, pairing.yes, pairing.unknown), "$pairing")
    }

    @Then("the pairing {string} is weighed by the models of the sites")
    fun weighed(key: String) {
        val pairing = pairings.getPairing(key).body!!
        assertTrue((pairing.weight ?: 0.0) > 0.0, "$pairing")
    }

    /** The user says the work has the value [key] of the [facet]; what follows of it done in the background. */
    @When("the user says the work {string} of {string} has the {string} {string}")
    fun says(work: String, source: String, facet: String, key: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(facet, added = true, key = key))
        background.run()
    }

    /** The user says the work has not the value [key] of the [facet]; what follows of it done in the background. */
    @When("the user says the work {string} of {string} has not the {string} {string}")
    fun saysNot(work: String, source: String, facet: String, key: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(facet, added = false, key = key))
        background.run()
    }

    /** "No other …": the work has no value of the [facet] but those the user said, the unconfirmed going. */
    @When("the user says the work {string} of {string} has no other {string}")
    fun noOther(work: String, source: String, facet: String) {
        corrections.completeFacet(source, idOf(source, work), facet)
    }

    @When("the user takes back that the work {string} of {string} has no other {string}")
    fun otherAgain(work: String, source: String, facet: String) {
        corrections.uncompleteFacet(source, idOf(source, work), facet)
    }

    /** The user takes back the word on the values [keys] (by commas) of the [facet] of the work. */
    @When("the user takes back the {string} {string} of the work {string} of {string}")
    fun takesBack(facet: String, keys: String, work: String, source: String) =
        keys.split(", ").forEach { corrections.uncorrectFacet(source, idOf(source, work), facet, it) }

    @Then("the values of the {string} of {string} found by {string} to add to a work include {string}")
    fun foundToAdd(facet: String, source: String, piece: String, key: String) {
        val found = search.listFacetValues(source, facet, piece, ALL).body!!.map { it.key }
        assertTrue(key in found, "$key among $found")
    }

    @Then("the filter of the {string} of {string} found by {string} lists {string}")
    fun foundInFilter(facet: String, type: String, piece: String, key: String) {
        val found = filters.listFilterValues(type, facet, piece, 0, ALL, null).body!!.propertyValues.map { it.key }
        assertTrue(key in found, "$key among $found")
    }

    private companion object {
        /** The values the field of a value to add lists at most. */
        const val LIMIT = 10

        /** The values found asked for at most: every one the scenario's few works have. */
        const val ALL = 50
    }
}
