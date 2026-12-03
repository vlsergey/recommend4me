package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.boot.SpringApplication
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ConfigurableApplicationContext

/** The queue of the background works as the page of the models lists it, and one work of it as it stands. */
class TaskSteps(
    private val captures: CaptureController,
    private val tasks: TasksController,
    private val background: HeldBackground,
    private val context: ConfigurableApplicationContext,
) {
    /** The work of the queue the scenario follows: one a page planned. */
    private var followed: QueuedTask? = null

    @When("the extension sends a page of the work {string} of {string}")
    fun sent(work: String, source: String) {
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", "$work|A tale of $work||A tale||"))
    }

    @Then("the queue lists a work planned, with the reason it was planned for")
    fun planned() {
        val listed = tasks.listTasks().body!!
        val work = listed.firstOrNull { it.state == QueuedTask.State.PLANNED }
        assertNotNull(work, "a planned work among $listed")
        assertTrue(work.reasons.isNotEmpty() && work.due != null, "$work")
        followed = work
    }

    @Then("that work is told as planned") fun toldPlanned() = assertEquals(QueuedTask.State.PLANNED, told()?.state)

    @When("the background has run") fun ran() = background.run()

    /**
     * The application started again on the data as they are: what its start plans of what the data say planned — held,
     * as all of the background, till the scenario says it has run.
     */
    @When("the application starts again")
    fun started() = context.publishEvent(ApplicationReadyEvent(SpringApplication(), arrayOf(), context, Duration.ZERO))

    @Then("the queue lists the works done, the last one told as done")
    fun listedDone() {
        val done = tasks.listTasks().body!!.filter { it.state == QueuedTask.State.FINISHED }
        assertTrue(done.isNotEmpty() && done.all { it.ended != null }, "$done")
        // A work of no scope of works: what a screen waits on, asked by its kind and what it is of
        followed = done.first { it.works == null }
        val told = told()
        assertEquals(QueuedTask.State.FINISHED, told?.state)
        assertNotNull(told?.ended)
    }

    @Then("the work {string} of {string} is told as planned")
    fun kindPlanned(what: String, type: String) =
        assertEquals(
            QueuedTask.State.PLANNED,
            tasks.getTask(TaskKind.valueOf(what), type, null, null, null).body?.state,
        )

    @Then("the work {string} of {string} is told as done")
    fun kindDone(what: String, type: String) =
        assertEquals(
            QueuedTask.State.FINISHED,
            tasks.getTask(TaskKind.valueOf(what), type, null, null, null).body?.state,
        )

    /** The work followed as it stands now; null of one neither to come nor among the last done. */
    private fun told(): QueuedTask? {
        val work = followed!!
        return tasks.getTask(work.what, work.type, work.source, work.facet, work.item).body
    }
}
