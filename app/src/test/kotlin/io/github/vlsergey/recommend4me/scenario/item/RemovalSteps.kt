package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.PlannedTask
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A work removed from the library, and a removal a stop cut short. */
class RemovalSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val records: QueuedTasks,
    private val tasks: TasksController,
    private val pages: PagesController,
) {
    /** The application's numbers of the works of the scenario, by their sites' ids: a work removed has none. */
    private val ids = HashMap<Pair<String, String>, Long>()

    private fun idOf(source: String, siteId: String): Long =
        ids.getOrPut(source to siteId) {
            stores.source(source)?.items?.idOf(siteId) ?: error("$source has no work $siteId")
        }

    private fun removing(source: String) = Task(KeyedKind.REMOVE_SITE_ITEMS, source = source)

    @When("the user removes the work {string} of {string}")
    fun removes(siteId: String, source: String) =
        assertEquals(204, items.removeItem(source, idOf(source, siteId)).statusCode.value())

    /** The work removed is none to the user: not to be opened, removing it again refused. */
    @Then("the work {string} of {string} is gone from the library")
    fun gone(siteId: String, source: String) {
        val id = idOf(source, siteId)
        assertNotFound(Refusal.NO_SUCH_ITEM) { items.getItem(source, id) }
        assertNotFound(Refusal.NO_SUCH_ITEM) { items.removeItem(source, id) }
    }

    /**
     * An outer cause: the removal asked — journaled in the site's file, its work planned — and the application stopped
     * as the work removed it, "before anything of it went", or "once its item went", the site's item gone, the rest of
     * the work's rows left. As a stop leaves them, so written here.
     */
    @Given("the application stopped while removing the work {string} of {string}, {}")
    fun cutShort(siteId: String, source: String, how: String) {
        val now = Instant.now()
        // Of a run before this one: of a number of plan below this run's first
        records.planned(
            0,
            PlannedTask(removing(source), now, now, mapOf("removal" to 1), TaskPriority.BACKGROUND, null),
        )
        stores.source(source)!!.removedItems.begun(idOf(source, siteId), now)
        when (how) {
            "before anything of it went" -> Unit
            "once its item went" -> stores.source(source)!!.items.remove(idOf(source, siteId))
            else -> error("no stop \"$how\" of a removal")
        }
    }

    /**
     * Of the work nothing left to the user: not to be opened, on no page of the list of its site, its site's page of no
     * work — the extension's look at it —, and no removal of its type running, waiting or planned.
     */
    @Then("nothing of the work {string} of {string} is left, the queue keeping no removal")
    fun nothingLeft(siteId: String, source: String) {
        val id = idOf(source, siteId)
        val store = stores.source(source)!!
        assertNotFound(Refusal.NO_SUCH_ITEM) { items.getItem(source, id) }
        val listed = items.page(store.type, ItemQuery(sources = listOf(source), limit = WHOLE_SITE)).items
        assertTrue(listed.none { it.source == source && it.item == id }, "the work on the list of $source")
        assertNull(pages.getPage(store.source.itemUrl(siteId)).body!!.item, "the site's page of the work")
        val removal = tasks.getTask(TaskKind.REMOVE_SITE_ITEMS, store.type, source).body
        assertTrue(removal == null || removal.state == QueuedTask.State.FINISHED, "the removal ${removal?.state}")
    }

    private companion object {
        /** More works than a site of the scenarios has: the list of it on one page. */
        const val WHOLE_SITE = 100_000
    }
}
