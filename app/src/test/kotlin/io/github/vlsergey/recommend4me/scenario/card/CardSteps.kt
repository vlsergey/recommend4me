package io.github.vlsergey.recommend4me.scenario.card

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.card.CardRestart
import io.github.vlsergey.recommend4me.card.EndsAsked
import io.github.vlsergey.recommend4me.card.TestCard
import io.github.vlsergey.recommend4me.status.StatusController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The card lost to the application ([TestCard], the card of the tests), what the status tells of it, and whether the
 * application ends to be started again ([EndsAsked], the end of the tests: the code kept).
 */
class CardSteps(
    private val card: TestCard,
    private val ends: EndsAsked,
    private val status: StatusController,
    private val background: HeldBackground,
) {
    /** How many ends were asked before the scenario's last loss of the card. */
    private var endsBefore = 0

    @When("the card is lost to the application by the CUDA error {int}")
    fun lost(error: Int) {
        endsBefore = ends.codes.size
        card.lose(error, "the card's free memory asked")
    }

    @Then("the status tells the card lost by the CUDA error {int}, the application starting itself again")
    fun restarting(error: Int) = told(error, restarting = true)

    @Then("the status tells the card lost by the CUDA error {int}, the application going on without it")
    fun goingOn(error: Int) = told(error, restarting = false)

    private fun told(error: Int, restarting: Boolean) {
        val told = assertNotNull(status.getStatus().body!!.card, "the card told lost")
        assertEquals(error, told.error)
        assertEquals(restarting, told.restarting)
    }

    /** The background runs: the application ends with the code run.bat starts it again of, once. */
    @Then("the application ends with the code run.bat starts it again of")
    fun ends() {
        background.run()
        assertEquals(listOf(CardRestart.EXIT_CODE), ends.codes.drop(endsBefore))
    }

    @Then("the application does not end")
    fun goesOn() {
        background.run()
        assertEquals(emptyList(), ends.codes.drop(endsBefore))
    }
}
