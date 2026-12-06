package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** A work removed from the library, and a removal a stop cut short. */
class RemovalSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val tasks: Tasks,
    private val records: QueuedTasks,
) {
    /** The application's numbers of the works of the scenario, by their sites' ids: a work removed has none. */
    private val ids = HashMap<Pair<String, String>, Long>()

    private fun idOf(source: String, siteId: String): Long =
        ids.getOrPut(source to siteId) {
            stores.source(source)?.items?.idOf(siteId) ?: error("$source has no work $siteId")
        }

    private fun removing(source: String) = Task(KeyedKind.REMOVE_SITE_ITEMS, type = stores.typeOf(source).id)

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
     * The removal begun as the request begins it — the work kept in the queue — and the application stopped then:
     * "before anything of it went", or "once its item went", the site's item gone, the rest of the work's rows left.
     */
    @Given("the application stopped while removing the work {string} of {string}, {}")
    fun cutShort(siteId: String, source: String, how: String) {
        val now = Instant.now()
        // Of a run before this one: of a number of plan below this run's first
        records.planned(removing(source), 0, now, now, mapOf("removal" to 1), TaskPriority.USER, null)
        tasks.keys.want(removing(source), listOf("$source\t${idOf(source, siteId)}"))
        when (how) {
            "before anything of it went" -> Unit
            "once its item went" -> stores.source(source)!!.items.remove(idOf(source, siteId))
            else -> error("no stop \"$how\" of a removal")
        }
    }

    /** Of the work nothing left in any database: its site's item, its work; and no removal of its type in the queue. */
    @Then("nothing of the work {string} of {string} is left, the queue keeping no removal")
    fun nothingLeft(siteId: String, source: String) {
        val id = idOf(source, siteId)
        assertFalse(stores.source(source)!!.items.exists(id), "the site's item")
        assertEquals(emptyMap(), stores.typeOf(source).works.worksOf(listOf(ItemKey(source, id))), "its work")
        assertEquals(emptyList(), tasks.keys.wanted(removing(source)))
    }
}
