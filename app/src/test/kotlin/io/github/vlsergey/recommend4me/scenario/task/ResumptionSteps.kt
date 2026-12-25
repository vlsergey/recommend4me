package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.scenario.suggestion.TagOfferSteps
import io.github.vlsergey.recommend4me.task.PlannedTask
import io.github.vlsergey.recommend4me.task.QueueKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskScope
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The works a stop left in the queue — an outer cause: the process ended with works planned, their rows kept
 * ([QueuedTasks]) —, taken by their owners as the application starts ([Tasks.resumption]) and planned again of their
 * reasons, as the page of the background works lists them: to be done, then done.
 */
class ResumptionSteps(private val tasks: Tasks, private val records: QueuedTasks, private val page: TasksController) {
    @Given("a work of every kind an owner resumes left in the queue by a run before this one")
    fun left() {
        val kinds = tasks.resumption.kinds
        assertTrue(kinds.isNotEmpty())
        val now = Instant.now()
        kinds.forEach { what ->
            // Of what its kind is of — every work, the content type, or a site of it —; of a run before this one: of a
            // number of plan below this run's first
            val kind = QueueKind.of(what)
            val left =
                when (kind.scope) {
                    TaskScope.COMMON -> Task(kind)
                    TaskScope.TYPE -> Task(kind, type = TagOfferSteps.TYPE)
                    TaskScope.SOURCE -> Task(kind, source = TagOfferSteps.SITE)
                }
            records.planned(0, PlannedTask(left, now, now, mapOf("start" to 1), TaskPriority.BACKGROUND, null))
        }
    }

    /** Every kind of work the run before this one left listed by the page as one to be done: planned or waiting. */
    @Then("the page of the background works lists a work of every kind the run before this one left, to be done")
    fun planned() = assertEquals(emptyList(), tasks.resumption.kinds.filter { it !in toBeDone() })

    /** No kind of work the run before this one left listed by the page as one to be done: every one done. */
    @Then("the page of the background works lists none of the kinds the run before this one left to be done")
    fun done() = assertEquals(emptyList(), tasks.resumption.kinds.filter { it in toBeDone() })

    /** The kinds of the works the page lists to be done. */
    private fun toBeDone() = page.listTasks().body!!.rows.filter { it.planned != null }.map { it.what }.toSet()
}
