package io.github.vlsergey.recommend4me.scenario.task

import io.cucumber.java.After
import io.cucumber.java.en.Given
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The background works paused from their page and let go on: the queue of the application told paused and the card set
 * aside, then going on and the card given back — paused and let go on in one step, the classes of the tests sharing the
 * application's queue; and what a pause does to the works, on a queue of its own, its database in a folder of its own.
 */
class PauseSteps(private val tasks: TasksController, private val card: TestCard) {
    /** The queue as the page listed it, and the card, while paused and after going on. */
    private var paused: Pair<Boolean, Boolean>? = null
    private var goingOn: Pair<Boolean, Boolean>? = null

    @When("the user pauses the background works, then lets them go on")
    fun pausedThenGoingOn() {
        try {
            assertEquals(TaskPause(true), tasks.pauseTasks(TaskPause(true)).body)
            paused = tasks.listTasks().body!!.paused to card.aside
        } finally {
            assertEquals(TaskPause(false), tasks.pauseTasks(TaskPause(false)).body)
        }
        goingOn = tasks.listTasks().body!!.paused to card.aside
    }

    @Then("the queue was told paused, the card set aside; then going on, the card given back")
    fun toldPausedThenGoingOn() {
        assertEquals(true to true, paused)
        assertEquals(false to false, goingOn)
    }

    /** The folder of the queue of its own, its database, its background and the queue. */
    private var folder: Path? = null
    private var database: AppDatabase? = null
    private val background = HeldBackground()
    private var queue: Tasks? = null

    /** The work the scenario plans on the queue of its own, and whether it ran. */
    private val work = Task(KeyedKind.PREDICT_WORKS, type = "paused")
    private var ran = false

    @Given("a queue of its own, paused")
    fun ownQueue() {
        folder = createTempDirectory("queue")
        database = AppDatabase(DataFolder(folder.toString()))
        queue = Tasks(background, QueuedTasks(database!!)).also { it.paused = true }
    }

    @When("a work is planned on it and its background has run")
    fun plannedWhilePaused() {
        queue!!.plan(work, Instant.now(), "asked") { ran = true }
        background.run()
    }

    @Then("the work stays planned, not run")
    fun stayedPlanned() {
        assertFalse(ran)
        assertTrue(queue!!.planned.any { it.work == work }, "${queue!!.planned}")
    }

    @Then("a queue started anew on its database is paused, a work running on it told to give way as it is paused")
    fun startedPaused() {
        val again = Tasks(HeldBackground(), QueuedTasks(database!!))
        assertTrue(again.paused)
        again.paused = false
        val toldToGiveWay = inBackground {
            again.run(Task(KeyedKind.PREDICT_WORKS, type = "running")) {
                val before = again.outranked
                again.paused = true
                // A work of the user's priority by the pause alone: nothing the user asked for waits
                !before && again.outranked
            }
        }
        assertTrue(toldToGiveWay)
    }

    @When("it goes on and its background has run")
    fun wentOn() {
        queue!!.paused = false
        background.run()
    }

    @Then("the work is done")
    fun done() {
        assertTrue(ran)
        assertFalse(queue!!.paused)
    }

    @After
    fun closed() {
        database?.destroy()
        @OptIn(kotlin.io.path.ExperimentalPathApi::class) folder?.deleteRecursively()
    }
}
