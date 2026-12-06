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

    /**
     * The status tells the card lost, and the background runs: "starting itself again: it ends with the code run.bat
     * starts it again of" — once —, or "going on without it: it does not end".
     */
    @Then("the status tells the card lost by the CUDA error {int}, the application {}")
    fun told(error: Int, how: String) {
        val restarting =
            when (how) {
                "starting itself again: it ends with the code run.bat starts it again of" -> true
                "going on without it: it does not end" -> false
                else -> error("no way \"$how\" of the application without its card")
            }
        val told = assertNotNull(status.getStatus().body!!.card, "the card told lost")
        assertEquals(error, told.error)
        assertEquals(restarting, told.restarting)
        background.run()
        assertEquals(if (restarting) listOf(CardRestart.EXIT_CODE) else emptyList(), ends.codes.drop(endsBefore))
    }
}
