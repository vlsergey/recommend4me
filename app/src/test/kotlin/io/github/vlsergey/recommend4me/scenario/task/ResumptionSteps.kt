package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.task.QueueKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.inBackground
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The works a stop left in the queue ([QueuedTasks]), taken by their owners at the start ([Tasks.resumption]) and
 * planned again of their reasons.
 */
class ResumptionSteps(
    private val tasks: Tasks,
    private val records: QueuedTasks,
    private val background: HeldBackground,
) {
    @Given("a work of every kind an owner resumes left in the queue by a run before this one")
    fun left() {
        val kinds = tasks.resumption.kinds
        assertTrue(kinds.isNotEmpty())
        val now = Instant.now()
        kinds.forEach { what ->
            val left = Task(QueueKind.of(what), "books", SITE, "tags", null, WorkScope.MARKED)
            // Of a run before this one: of a number of plan below this run's first
            records.planned(left, 0, now, now, mapOf("start" to 1), TaskPriority.BACKGROUND, null)
        }
    }

    @When("the start takes the works the last run left") fun resumed() = inBackground { tasks.resumption.resumeLeft() }

    @Then("every one is taken by its owner, none left of a run before, and done as the background runs")
    fun taken() {
        assertEquals(emptyList(), tasks.resumption.kinds.filter { records.left(it).isNotEmpty() })
        background.run()
    }

    private companion object {
        /** The site of the works left: a site of the tests' plugins. */
        const val SITE = "tagsite"
    }
}
