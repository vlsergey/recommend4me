package io.github.vlsergey.recommend4me.scenario.card

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.card.CardRestart
import io.github.vlsergey.recommend4me.card.ProcessEnd
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A process ended at once ([ProcessEnd]): what run.bat starts the application again of when the card is lost to it. A
 * process of its own is ended, not the tests'.
 */
class ProcessEndSteps {
    /** The process the scenario ended. */
    private var ended: Process? = null

    @When("a process of its own is ended at once with the code of the card lost")
    fun end() {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val process =
            ProcessBuilder(
                    java,
                    "--enable-native-access=ALL-UNNAMED",
                    "-cp",
                    System.getProperty("java.class.path"),
                    ProcessEndedAtOnce::class.java.name,
                )
                .inheritIO()
                .start()
        assertTrue(process.waitFor(WAIT_S, TimeUnit.SECONDS), "the process did not end")
        ended = process
    }

    @Then("the process ends with the code run.bat starts the application again of")
    fun endedWithRestart() = assertEquals(CardRestart.EXIT_CODE, ended!!.exitValue())

    private companion object {
        const val WAIT_S = 30L
    }
}

/** A process that ends itself at once with the code of a card lost ([ProcessEnd]). */
object ProcessEndedAtOnce {
    @JvmStatic
    fun main(args: Array<String>) {
        ProcessEnd.now(CardRestart.EXIT_CODE)
    }
}
