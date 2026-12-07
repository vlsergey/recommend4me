package io.github.vlsergey.recommend4me.scenario.background

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.background.HeldBackground
import kotlin.test.assertEquals

/**
 * The rounds the application does again and again as it runs — the files of the databases compacted when mostly unused,
 * the requests stalled told in the log — as they go round in the application, here when the scenario says.
 */
class RoundSteps(private val background: HeldBackground) {
    @Then("the application's rounds, gone round once, are {string}")
    fun goneRound(names: String) = assertEquals(names.split(", ").toSet(), background.goRound())
}
