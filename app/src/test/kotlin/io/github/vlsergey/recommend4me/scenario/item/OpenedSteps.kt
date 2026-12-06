package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemDetails
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Tasks
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The card of a work opened, prepared with no write (owner, 2026-11-30: "without a write to the database at all — let
 * the standard work of scoring write it"): its prediction made on the spot by the models kept and shown, nothing
 * planned in the queue by the opening.
 */
class OpenedSteps(private val stores: Stores, private val items: ItemsController, private val tasks: Tasks) {
    /** The card the user opened last. */
    private var card: ItemDetails? = null

    /** What the queue had planned before the card was opened. */
    private var planned: List<Any> = emptyList()

    @When("the user opens the work {string} of {string}")
    fun opened(work: String, source: String) {
        planned = tasks.planned.map { it.work }
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        card = items.getItem(source, id).body!!
    }

    @Then("its card shows the prediction made on the spot, the opening planning nothing")
    fun predicted() {
        assertNotNull(card!!.summary.prediction, "the card's prediction made on the spot")
        assertEquals(planned, tasks.planned.map { it.work }, "the opening planned nothing")
    }
}
