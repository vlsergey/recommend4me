package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemDetails
import io.github.vlsergey.recommend4me.api.model.ItemPrediction
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.TasksController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The card of a work opened, prepared with no write (owner, 2026-11-30: "without a write to the database at all — let
 * the standard work of scoring write it"): its prediction made on the spot by the models kept and shown, nothing
 * planned in the queue by the opening — as the page of the background works shows the queue.
 */
class OpenedSteps(private val stores: Stores, private val items: ItemsController, private val tasks: TasksController) {
    /** The card the user opened last. */
    private var card: ItemDetails? = null

    /** What the model of the grades made of the work the user opened last. */
    private var made: ItemPrediction? = null

    /** What the page of the background works showed to come before the card was opened. */
    private var coming: List<String> = emptyList()

    @When("the user opens the work {string} of {string}")
    fun opened(work: String, source: String) {
        coming = coming()
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        // The screen reads the work, its facets and its prediction, each apart
        card = items.getItem(source, id).body!!
        items.getItemFacets(source, id)
        made = items.getItemPrediction(source, id).body!!
    }

    @Then("its card shows the prediction made on the spot, the opening planning nothing")
    fun predicted() {
        assertNotNull(card, "the card read")
        assertNotNull(made!!.prediction, "the card's prediction made on the spot")
        assertEquals(coming, coming(), "the opening planned nothing")
    }

    /** The works the page of the background works shows waiting or planned. */
    private fun coming(): List<String> =
        tasks
            .listTasks()
            .body!!
            .works
            .filter { it.state == QueuedTask.State.WAITING || it.state == QueuedTask.State.PLANNED }
            .map { "${it.what} ${it.type} ${it.source} ${it.facet} ${it.item} ${it.works}" }
}
