package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskStep
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.TasksController
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The queue of the background works as the page of the models lists it, and one work of it as it stands. */
class TaskSteps(
    private val captures: CaptureController,
    private val tasks: TasksController,
    private val background: HeldBackground,
    private val queue: Tasks,
) {
    /** The work of the queue the scenario follows: one a page planned. */
    private var followed: QueuedTask? = null

    @When("the extension sends a page of the work {string} of {string}")
    fun sent(work: String, source: String) {
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", "$work|A tale of $work||A tale||"))
    }

    @Then("the queue lists a work planned, with the reason it was planned for")
    fun planned() {
        val listed = tasks.listTasks().body!!.works
        val work = listed.firstOrNull { it.state == QueuedTask.State.PLANNED }
        assertNotNull(work, "a planned work among $listed")
        assertTrue(work.reasons.isNotEmpty() && work.due != null, "$work")
        followed = work
    }

    @Then("that work is told as planned") fun toldPlanned() = assertEquals(QueuedTask.State.PLANNED, told()?.state)

    @When("the background has run") fun ran() = background.run()

    @Then("the queue lists the works done, the last one told as done")
    fun listedDone() {
        val done = tasks.listTasks().body!!.works.filter { it.state == QueuedTask.State.FINISHED }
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

    @Then("the work {string} of {string} is told as planned, for {string}")
    fun kindPlannedFor(what: String, type: String, reason: String) {
        val told = tasks.getTask(TaskKind.valueOf(what), type, null, null, null).body
        assertEquals(QueuedTask.State.PLANNED, told?.state)
        assertTrue(told!!.reasons.any { it.key.value == reason }, "${told.reasons}")
    }

    @Then("the work {string} of {string} is told as done")
    fun kindDone(what: String, type: String) =
        assertEquals(
            QueuedTask.State.FINISHED,
            tasks.getTask(TaskKind.valueOf(what), type, null, null, null).body?.state,
        )

    /** The queue as the page of the models listed it while a work ran. */
    private var listedRunning: List<QueuedTask> = emptyList()

    /**
     * A work of the queue run in the background — the sizes of the works of the [type] measured — that tells, half
     * done, the step it is at, of the [facet]; the page of the models lists the queue then, as it asks again and again.
     */
    @When("the queue is listed as a work of {string} runs, half done fitting {string}")
    fun listedWhileRunning(type: String, facet: String) {
        listedRunning = inBackground {
            queue.run(Task(WholeKind.MEASURE_WORK_SIZES, type = type)) {
                queue.progress(HALF, TaskStep.FIT_FACET, facet)
                tasks.listTasks().body!!.works
            }
        }
    }

    @Then("the queue listed the work running, half done, at fitting {string}")
    fun listedRunning(facet: String) {
        val running = listedRunning.single { it.state == QueuedTask.State.RUNNING }
        assertEquals(TaskKind.MEASURE_WORK_SIZES, running.what)
        assertEquals(HALF, running.progress)
        assertEquals(TaskStep.FIT_FACET, running.step)
        assertEquals(facet, running.stepOf)
    }

    /** The work followed as it stands now; null of one neither to come nor among the last done. */
    private fun told(): QueuedTask? {
        val work = followed!!
        return tasks.getTask(work.what, work.type, work.source, work.facet, work.item).body
    }

    private companion object {
        /** Half of a work done, as it tells it. */
        const val HALF = 0.5
    }
}
