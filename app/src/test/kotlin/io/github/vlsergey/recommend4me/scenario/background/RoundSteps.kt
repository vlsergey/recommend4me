package io.github.vlsergey.recommend4me.scenario.background

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import kotlin.test.assertEquals

/**
 * The rounds the application does again and again as it runs — the files of the databases compacted when mostly unused,
 * the requests stalled told in the log — as they go round in the application, here when the scenario says.
 */
class RoundSteps(private val background: HeldBackground) {
    /** The rounds the last going round went. */
    private var gone: Set<String> = emptySet()

    @When("the application's rounds go round")
    fun goRound() {
        gone = background.goRound()
    }

    @Then("the rounds gone are {string}") fun went(names: String) = assertEquals(names.split(", ").toSet(), gone)
}
