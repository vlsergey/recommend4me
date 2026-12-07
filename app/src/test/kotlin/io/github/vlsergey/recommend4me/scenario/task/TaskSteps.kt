package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskStep
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.TasksController
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The queue of the background works as their page lists it, and one work of it as it stands for a screen waiting on it.
 */
class TaskSteps(
    private val tasks: TasksController,
    private val background: HeldBackground,
    private val queue: Tasks,
) {
    @When("the background has run") fun ran() = background.run()

    /**
     * The page of the background works, a row a work: what it does ("work", the key the interface words it by), what it
     * is "of" (a content type), its "state" — planned, waiting, running or done —, a reason it was planned "for", its
     * "progress" and the "step" it is at. A work is told so to a screen waiting on it, asked by what it is; one not
     * done yet is listed so on the page, with when it is due and why. Every work the page lists planned is listed with
     * when it is due, every one done with when it ended.
     */
    @Then("the page of the background works shows:")
    fun shows(rows: DataTable) {
        val listed = tasks.listTasks().body!!.works
        listed.forEach {
            if (it.state == QueuedTask.State.PLANNED) assertTrue(it.reasons.isNotEmpty() && it.due != null, "$it")
            if (it.state == QueuedTask.State.FINISHED) assertNotNull(it.ended, "$it")
        }
        rows.asMaps().forEach { row ->
            val told = tasks.getTask(TaskKind.forValue(row.getValue("work")!!), row["of"], null, null, null).body
            assertEquals(STATES.getValue(row.getValue("state")!!), told?.state, "$row: $told")
            assertTrue(fits(told!!, row), "$row: $told")
            if (told.state == QueuedTask.State.FINISHED) assertNotNull(told.ended, "$told") else listed(listed, row)
        }
    }

    /**
     * The page of the background works as it is asked again and again while a work runs in the background — the sizes
     * of the works of the [type] measured —, the work telling, half done, the step it is at, of the [facet].
     */
    @Then(
        "the page of the background works, as a work measuring the sizes of the works of {string} runs, half done " +
            "fitting {string}, shows:"
    )
    fun showsWhileRunning(type: String, facet: String, rows: DataTable) {
        val listed = inBackground {
            queue.run(Task(WholeKind.MEASURE_WORK_SIZES, type = type)) {
                queue.progress(HALF, TaskStep.FIT_FACET, facet)
                tasks.listTasks().body!!.works
            }
        }
        rows.asMaps().forEach { listed(listed, it) }
    }

    /** The work of the [row] among those [listed], its facts as the row tells them. */
    private fun listed(listed: List<QueuedTask>, row: Map<String?, String?>) {
        val state = STATES.getValue(row.getValue("state")!!)
        val kind = TaskKind.forValue(row.getValue("work")!!)
        val works = listed.filter {
            it.what == kind && it.state == state && (row["of"] == null || it.type == row["of"])
        }
        val work = works.firstOrNull { fits(it, row) }
        assertNotNull(work, "$row among $listed")
    }

    private fun fits(work: QueuedTask, row: Map<String?, String?>) =
        (row["for"] == null || work.reasons.any { it.key.value == row["for"] }) &&
            (row["progress"] == null || row["progress"] == "${Math.round((work.progress ?: 0.0) * PERCENT)} %") &&
            (row["step"] == null || row["step"] == "${work.step?.value} of ${work.stepOf}")

    private companion object {
        /** Half of a work done, as it tells it. */
        const val HALF = 0.5

        /** A share as the page tells it. */
        const val PERCENT = 100

        /** The states of a work as the page words them. */
        val STATES =
            mapOf(
                "planned" to QueuedTask.State.PLANNED,
                "waiting" to QueuedTask.State.WAITING,
                "running" to QueuedTask.State.RUNNING,
                "done" to QueuedTask.State.FINISHED,
            )
    }
}
