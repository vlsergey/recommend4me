package io.github.vlsergey.recommend4me.scenario.pairing

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.pairing.PairingsController
import io.github.vlsergey.recommend4me.scenario.character.characterKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The pairings of every type with universes as their screen lists them. */
class PairingSteps(private val stores: Stores, private val pairings: PairingsController) {

    /** The pairing as a scenario names it, by its two characters ([characterRef]). */
    @Then("the screen of the pairings lists {string} named {string}, the user saying a work has it")
    fun listed(ref: String, name: String) {
        val all = pairings.listPairings().body!!
        val key = stores.characterKey(UniverseFacets.PAIRINGS, ref)
        val pairing = assertNotNull(all.firstOrNull { it.key == key }, "$ref among ${all.map { it.key }}")
        assertTrue(pairing.name == name && pairing.yes >= 1, "$pairing")
    }

    /** The pairing as a scenario names it is none of those the screen lists. */
    @Then("the screen of the pairings lists no {string}")
    fun notListed(ref: String) {
        val key = stores.characterKey(UniverseFacets.PAIRINGS, ref)
        val all = pairings.listPairings().body!!.map { it.key }
        assertTrue(key !in all, "$ref among $all")
    }
}
