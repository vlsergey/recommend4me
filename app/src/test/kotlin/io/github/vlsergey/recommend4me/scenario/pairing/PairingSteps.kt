package io.github.vlsergey.recommend4me.scenario.pairing

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.pairing.PairingsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The pairings of every type with universes as their screen lists them, and as a work is offered them. */
class PairingSteps(
    private val stores: Stores,
    private val pairings: PairingsController,
    private val suggestions: SuggestionsController,
) {

    @Then("the screen of the pairings lists {string} named {string}, the user saying a work has it")
    fun listed(key: String, name: String) {
        val all = pairings.listPairings().body!!
        val pairing = assertNotNull(all.firstOrNull { it.key == key }, "$key among ${all.map { it.key }}")
        assertTrue(pairing.name == name && pairing.yes >= 1, "$pairing")
    }

    /** A pairing among those "…" offers the work, with the model's chance of it. */
    @Then("the work {string} of {string} is offered the pairing {string} with the model's chance")
    fun offered(work: String, source: String, key: String) {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        val more = suggestions.getCandidates(source, id, UniverseFacets.PAIRINGS, null, null).body!!
        val pairing = assertNotNull(more.firstOrNull { it.key == key }, "$key among ${more.map { it.key }}")
        assertNotNull(pairing.chance, "the chance of $key")
    }
}
