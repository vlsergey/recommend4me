package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.task.QueueKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The works a stop left in the queue ([QueuedTasks]), taken by their owners as the application starts
 * ([Tasks.resumption]) and planned again of their reasons.
 */
class ResumptionSteps(private val tasks: Tasks, private val records: QueuedTasks) {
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

    /** Every work a run before this one left taken by its owner as the application started, done as it ran. */
    @Then("no work a run before this one left is in the queue, every one taken by its owner")
    fun taken() = assertEquals(emptyList(), tasks.resumption.kinds.filter { records.left(it).isNotEmpty() })

    private companion object {
        /** The site of the works left: a site of the tests' plugins. */
        const val SITE = "tagsite"
    }
}
