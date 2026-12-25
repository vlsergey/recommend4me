package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskLastRun
import io.github.vlsergey.recommend4me.api.model.TaskRow
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.suggestion.CountingSuggester
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The queue of the background works as their page lists it, and one work of it as it stands for a screen waiting on it.
 */
class TaskSteps(
    private val tasks: TasksController,
    private val background: HeldBackground,
) {
    @When("the background has run") fun ran() = background.run()

    /**
     * The page of the background works, a row a work: what it does ("work", the key the interface words it by), what it
     * is "of" (a content type) or of which "site", its "state" — planned, waiting, running or done —, a reason it was
     * planned "for", its "progress" ("told" of a share it told), the "step" it is at, and of a work over the works done
     * where it stopped ("to": "the end", or "the next run" it left the rest to) and as of when the values of its stage
     * are current ("current": "as of its run" — no earlier than it began). A work is told so to a screen waiting on it,
     * asked by what it is; one not done yet is listed so on the page, with when it is due and why. Every work the page
     * lists planned is listed with when it is due, every one done with when it ended. /
     */
    @Then("the page of the background works shows:")
    fun shows(rows: DataTable) {
        val listed = tasks.listTasks().body!!.rows
        listed.forEach { row ->
            row.planned?.let { if (it.turn == null) assertTrue(it.reasons.isNotEmpty() && it.due != null, "$row") }
        }
        rows.asMaps().forEach { row ->
            val told = tasks.getTask(TaskKind.forValue(row.getValue("work")!!), row["of"], row["site"]).body
            assertEquals(STATES.getValue(row.getValue("state")!!), told?.state, "$row: $told")
            listed(listed, row)
        }
    }

    /** Check the queue rows directly, including tasks with no individual status endpoint. */
    @Then("the page of the background works lists:")
    fun lists(rows: DataTable) {
        val listed = tasks.listTasks().body!!.rows
        rows.asMaps().forEach { listed(listed, it) }
    }

    /**
     * The row of the [kind] of the [site] of the content [type] on the page of the background works tells it done, with
     * how long its last run worked: done, when it began and when it ended, the end not before the beginning, and how
     * long it took among its last runs.
     */
    @Then("the graph of the background works tells {string} of {string} of {string} done, with how long it worked")
    fun graphTellsDone(kind: String, type: String, site: String) {
        val what = TaskKind.forValue(kind)
        val rows = tasks.listTasks().body!!.rows.filter { it.what == what && it.type == type && it.source == site }
        assertEquals(1, rows.size, "$rows")
        val row = rows.single()
        val run = assertNotNull(row.last, "$row")
        assertEquals(TaskLastRun.Outcome.DONE, run.outcome, "$row")
        assertTrue(!run.ended.isBefore(run.began) && row.durations.isNotEmpty(), "$row")
    }

    /** No work of the [kind] of the [type] listed by the page as one to be done — planned or waiting —: done. */
    @Then("the page of the background works lists no work {string} of {string} to be done")
    fun noneToBeDone(kind: String, type: String) {
        val what = TaskKind.forValue(kind)
        val left = tasks.listTasks().body!!.rows.filter { it.what == what && it.type == type && it.planned != null }
        assertTrue(left.isEmpty(), "$left")
    }

    /**
     * The page of the background works as the user asks it while a work of the background runs: the models of the
     * fields of the [source] fitted — of an answer of the user's, the fields the suggester of counts learns —, the page
     * asked as each of them is fitted, the work telling the step it is at: every row so on one of the pages asked, and
     * the work told in its state to a screen waiting on it, asked by what it is, at the same moments.
     */
    @Then("the page of the background works, asked as the models of the fields of {string} are fitted, shows:")
    fun showsWhileFitting(source: String, rows: DataTable) {
        val asked = ArrayList<List<TaskRow>>()
        val told = ArrayList<QueuedTask?>()
        CountingSuggester.fitting = {
            asked += tasks.listTasks().body!!.rows
            rows.asMaps().forEach { row ->
                told += tasks.getTask(TaskKind.forValue(row.getValue("work")!!), row["of"], row["site"]).body
            }
        }
        try {
            background.run()
        } finally {
            CountingSuggester.fitting = null
        }
        assertTrue(asked.isNotEmpty(), "no field of $source fitted by the suggester of counts")
        rows.asMaps().forEach { row ->
            assertTrue(asked.any { found(it, row) != null }, "$row among $asked")
            val kind = TaskKind.forValue(row.getValue("work")!!)
            val state = STATES.getValue(row.getValue("state")!!)
            assertTrue(told.any { it?.what == kind && it.state == state }, "$row told $told")
        }
    }

    /** The work of the [row] among those [listed], its facts as the row tells them. */
    private fun listed(listed: List<TaskRow>, row: Map<String?, String?>) =
        assertNotNull(found(listed, row), "$row among $listed")

    /** The work of the [row] among those [listed], in the state the row names, its facts as the row tells them. */
    private fun found(listed: List<TaskRow>, row: Map<String?, String?>): TaskRow? {
        val state = row.getValue("state")!!
        val kind = TaskKind.forValue(row.getValue("work")!!)
        return listed.firstOrNull {
            it.what == kind &&
                isIn(it, state) &&
                (row["of"] == null || it.type == row["of"]) &&
                (row["site"] == null || it.source == row["site"]) &&
                (row["priority"] == null || it.planned?.priority?.value == row["priority"]) &&
                fits(it, row)
        }
    }

    /** Whether the [work] is in the [state] a row of the page names: planned, waiting its turn, running or done. */
    private fun isIn(work: TaskRow, state: String) =
        when (state) {
            "planned" -> work.planned != null && work.planned!!.turn == null
            "waiting" -> work.planned?.turn != null
            "running" -> work.running != null
            else -> work.last != null
        }

    private fun fits(work: TaskRow, row: Map<String?, String?>) =
        (row["for"] == null || work.planned?.reasons.orEmpty().any { it.key.value == row["for"] }) &&
            (row["progress"] == null || row["progress"] == TOLD && work.running?.progress != null) &&
            (row["step"] == null || row["step"] == "${work.running?.step?.value} of ${work.running?.stepOf}") &&
            (row["to"] == null || row["to"] == stopped(work)) &&
            (row["current"] == null || row["current"] == AS_OF_ITS_RUN && currentSinceBegun(work))

    /**
     * Whether the values of the stage of a work over the works are current as of no earlier than its last run began: in
     * milliseconds, as the stage keeps its dates.
     */
    private fun currentSinceBegun(work: TaskRow) =
        work.last?.let { last ->
            work.nextAnchor?.let { !OffsetDateTime.parse(it).isBefore(last.began.truncatedTo(ChronoUnit.MILLIS)) }
        } == true

    /**
     * Where a work over the works stopped, as its last run on the page tells it: the end of the works it was to do, or
     * the rest left to the run planned again.
     */
    private fun stopped(work: TaskRow) = if (work.last?.wentOn != true) THE_END else WENT_ON

    private companion object {
        /** The share of a work done, told as it runs: whatever it is. */
        const val TOLD = "told"

        /** Where a work over the works stopped, as a row of the page words it. */
        const val THE_END = "the end"
        const val WENT_ON = "the next run"

        /** The values of a work over the works current as of its run, as a row of the page words it. */
        const val AS_OF_ITS_RUN = "as of its run"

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
