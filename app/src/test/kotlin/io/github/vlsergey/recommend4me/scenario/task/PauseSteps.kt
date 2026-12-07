package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TaskPause
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.card.TestCard
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.TasksController
import io.github.vlsergey.recommend4me.task.inBackground
import java.nio.file.Path
import java.time.Instant
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.assertEquals

/**
 * The background works paused from their page and let go on: the queue of the application told paused and the card set
 * aside, then going on and the card given back — let go on after the scenario whatever it did, the classes of the tests
 * sharing the application's queue; and what a pause does to the works, on a queue of its own, its database in a folder
 * of its own.
 */
class PauseSteps(private val tasks: TasksController, private val card: TestCard) {
    /** Whether the scenario paused the application's background works. */
    private var paused = false

    @When("^the user (pauses the background works|lets the background works go on)$")
    fun pressed(press: String) {
        paused = press.startsWith("pauses")
        assertEquals(TaskPause(paused), tasks.pauseTasks(TaskPause(paused)).body)
    }

    /** What the page of the background works tells of them, and the card: "paused" set aside, "going on" in use. */
    @Then("the page of the background works tells them {string}, the card {string}")
    fun told(state: String, used: String) =
        assertEquals(state to used, (if (tasks.listTasks().body!!.paused) PAUSED else GOING_ON) to card.used())

    private fun TestCard.used() = if (aside) "set aside" else "in use"

    /** The folder of the queue of its own, its database. */
    private var folder: Path? = null
    private var database: AppDatabase? = null

    /**
     * A queue of its own, paused, a work planned on it; a row a thing done to it, then what the work is — planned or
     * done — and what the queue is: paused or going on, and whether a work running on it is told to give way.
     */
    @Then("a queue of its own, paused, a work planned on it, goes:")
    fun ownQueue(rows: DataTable) {
        folder = createTempDirectory("queue")
        val database = AppDatabase(DataFolder(folder.toString())).also { this.database = it }
        val background = HeldBackground()
        val queue = Tasks(background, QueuedTasks(database)).also { it.paused = true }
        val work = Task(KeyedKind.PREDICT_WORKS, type = "paused")
        var ran = false
        queue.plan(work, Instant.now(), "asked") { ran = true }
        rows.asMaps().forEach { row ->
            val told =
                when (val done = row.getValue("as")!!) {
                    "its background has run" -> {
                        background.run()
                        stateOf(queue)
                    }
                    "it is started anew on its database" -> startedAnew(database)
                    "it goes on, its background run" -> {
                        queue.paused = false
                        background.run()
                        stateOf(queue)
                    }
                    else -> error("Nothing is done to a queue as \"$done\"")
                }
            val planned = queue.planned.any { it.work == work }
            val workState = if (ran) "done" else if (planned) "planned" else "neither"
            assertEquals(row.getValue("the work") to row.getValue("the queue"), workState to told, "$row")
        }
    }

    private fun stateOf(queue: Tasks) = if (queue.paused) PAUSED else GOING_ON

    /** A queue started anew on the [database]: paused or not, and whether a work running on it gives way as paused. */
    private fun startedAnew(database: AppDatabase): String {
        val again = Tasks(HeldBackground(), QueuedTasks(database))
        val state = stateOf(again)
        again.paused = false
        val toldToGiveWay = inBackground {
            again.run(Task(KeyedKind.PREDICT_WORKS, type = "running")) {
                val before = again.outranked
                again.paused = true
                // A work of the user's priority by the pause alone: nothing the user asked for waits
                !before && again.outranked
            }
        }
        return if (toldToGiveWay) "$state, a work running on it told to give way" else state
    }

    @After
    fun closed() {
        if (paused) tasks.pauseTasks(TaskPause(false))
        database?.destroy()
        @OptIn(kotlin.io.path.ExperimentalPathApi::class) folder?.deleteRecursively()
    }

    private companion object {
        /** The queue as the page tells it. */
        const val PAUSED = "paused"
        const val GOING_ON = "going on"
    }
}
