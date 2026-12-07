package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.pairing.PairingsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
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
    private val pairings: PairingsController,
    private val filters: FiltersController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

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

    /**
     * What the screen of a pairing shows of it, a row a fact: its "name", the works it is "said of" and "not clear of",
     * "weighed by the models of the sites" (yes, no).
     */
    @Then("the pairing {string} shows:")
    fun pairing(key: String, facts: Map<String, String>) {
        val pairing = pairings.getPairing(key).body!!
        facts.forEach { (fact, value) ->
            val shown =
                when (fact) {
                    "name" -> pairing.name
                    "said of" -> "${pairing.yes} works"
                    "not clear of" -> "${pairing.unknown} works"
                    "weighed by the models of the sites" -> if ((pairing.weight ?: 0.0) > 0.0) "yes" else "no"
                    else -> error("no fact \"$fact\" of a pairing")
                }
            assertEquals(value, shown, "$fact of $pairing")
        }
    }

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
