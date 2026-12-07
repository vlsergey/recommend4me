package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.After
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.SitePlugins
import io.github.vlsergey.recommend4me.api.model.TaskPause
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.card.TestCard
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.task.TasksController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The background works paused from their page and let go on: the queue of the application told paused and the card set
 * aside, then going on and the card given back — let go on after the scenario whatever it did, the classes of the tests
 * sharing the application's queue; and a work running as the user pauses them giving way.
 */
class PauseSteps(
    private val tasks: TasksController,
    private val card: TestCard,
    private val encoder: SitePlugins.WordsEncoder,
    private val siteWorks: SiteWorkSteps,
    private val background: HeldBackground,
) {
    /** Whether the scenario paused the application's background works. */
    private var paused = false

    @When("^the user (pauses the background works|lets the background works go on)$")
    fun pressed(press: String) {
        paused = press.startsWith("pauses")
        assertEquals(TaskPause(paused), tasks.pauseTasks(TaskPause(paused)).body)
    }

    /**
     * The chapters of the work sent as the site's page of them gives them — more than a batch of the encoder takes —,
     * and the background run: the user pausing the background works as the work encoding them runs, at its first batch.
     */
    @When("the user pauses the background works as the chapters of the work {string} of {string} are encoded")
    fun pausedWhileEncoding(work: String, source: String) {
        var once = false
        encoder.encodingWindows = { texts ->
            if (!once && texts.any { it.startsWith(TIDE) }) {
                once = true
                pressed(PAUSES)
            }
        }
        try {
            siteWorks.sendChapters(source, work, (1..CHAPTERS).map { PartData("c$it", it, "Chapter $it", "$TIDE $it") })
            background.run()
        } finally {
            encoder.encodingWindows = null
        }
        assertTrue(once, "the chapters of $work of $source were never encoded")
    }

    /** What the page of the background works tells of them, and the card: "paused" set aside, "going on" in use. */
    @Then("the page of the background works tells them {string}, the card {string}")
    fun told(state: String, used: String) =
        assertEquals(state to used, (if (tasks.listTasks().body!!.paused) PAUSED else GOING_ON) to card.used())

    private fun TestCard.used() = if (aside) "set aside" else "in use"

    @After
    fun closed() {
        encoder.encodingWindows = null
        if (paused) tasks.pauseTasks(TaskPause(false))
    }

    private companion object {
        /** The queue as the page tells it. */
        const val PAUSED = "paused"
        const val GOING_ON = "going on"

        /** The chapters of the work: more than a batch of the encoder takes, a work giving way between its batches. */
        const val CHAPTERS = 12

        /** What every chapter of the work begins with, as no other text of the tests does. */
        const val TIDE = "The tide of the pause"

        /** The press pausing the background works. */
        const val PAUSES = "pauses the background works"
    }
}
