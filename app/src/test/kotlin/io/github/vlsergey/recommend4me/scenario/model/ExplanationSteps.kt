package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.item.ExplanationController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus

/**
 * The expectation of a work told part by part: on its screen each part with its features, the strongest first, every
 * part and feature by the key of its label; on the site's page the parts alone; what every part is worth, the ranking
 * cross-validated without it; and what a model that had not seen a graded work says, fitted in the queue while the page
 * asks, none of an ungraded work.
 */
class ExplanationSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val explanations: ExplanationController,
    private val model: ModelController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @Then("the worth of the parts of {string} is measured of the whole model and of the part {string}")
    fun partWorth(type: String, label: String) {
        val worth = model.getPartWorth(type).body!!
        assertTrue(
            worth.full != null && worth.parts.any { it.labelKey == label && it.metrics != null },
            "parts ${worth.parts.map { it.labelKey }}",
        )
    }

    @Then(
        "the screen of the work {string} of {string} explains it part by part, the strongest first, {string} among them"
    )
    fun explained(work: String, source: String, label: String) {
        val explained = items.getItem(source, idOf(source, work)).body!!.explanation
        val part = explained.single { it.labelKey == label }
        assertTrue(part.features.isNotEmpty(), "parts ${explained.map { it.labelKey }}")
        // A feature of a value: the facet's label and the value as the data names it
        assertEquals(label, part.features.first().labelKey)
        assertNotNull(part.features.first().value)
        assertTrue(
            explained.all { g -> ':' in g.labelKey && g.features.all { ':' in it.labelKey } },
            "every label a key: $explained",
        )
        assertTrue(
            explained.zipWithNext().all { (a, b) -> abs(a.contribution) >= abs(b.contribution) },
            "strongest first",
        )
    }

    @Then("the page of the work {string} of {string} explains it by the parts alone")
    fun partsAlone(work: String, source: String) {
        val onPage = explanations.getExplanation(source, idOf(source, work)).body!!
        assertTrue(onPage.isNotEmpty() && onPage.all { it.features.isEmpty() }, "on a page $onPage")
    }

    /** Asked for, the model that had not seen the work fitted in the queue: the request answers so, not waiting. */
    @Then("the model that had not seen the work {string} of {string} is still being fitted")
    fun heldOutComing(work: String, source: String) =
        assertEquals(HttpStatus.ACCEPTED, explanations.getHeldOut(source, idOf(source, work)).statusCode)

    @Then("the model that had not seen the work {string} of {string} explains it")
    fun heldOut(work: String, source: String) {
        val heldOut = explanations.getHeldOut(source, idOf(source, work))
        assertEquals(HttpStatus.OK, heldOut.statusCode)
        assertTrue(heldOut.body!!.explanation.isNotEmpty())
    }

    @Then("of the work {string} of {string}, not graded, no model that had not seen it is told")
    fun noHeldOut(work: String, source: String) =
        assertEquals(HttpStatus.NO_CONTENT, explanations.getHeldOut(source, idOf(source, work)).statusCode)
}
