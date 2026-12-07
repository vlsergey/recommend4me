package io.github.vlsergey.recommend4me.scenario.pairing

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.pairing.PairingsController
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The pairings of every type with universes as their screen lists them. */
class PairingSteps(private val pairings: PairingsController) {

    @Then("the screen of the pairings lists {string} named {string}, the user saying a work has it")
    fun listed(key: String, name: String) {
        val all = pairings.listPairings().body!!
        val pairing = assertNotNull(all.firstOrNull { it.key == key }, "$key among ${all.map { it.key }}")
        assertTrue(pairing.name == name && pairing.yes >= 1, "$pairing")
    }
}
