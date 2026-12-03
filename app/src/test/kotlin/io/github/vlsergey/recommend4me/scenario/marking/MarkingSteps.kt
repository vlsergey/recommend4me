package io.github.vlsergey.recommend4me.scenario.marking

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.MarkingCardsRequest
import io.github.vlsergey.recommend4me.api.model.MarkingItem
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/** The marking of the application's values, value by value: the cards of the works to mark by one. */
class MarkingSteps(private val stores: Stores, private val marking: MarkingController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The card of a work of several items to mark by the [value] of the [facet] links to its other item. */
    @Then(
        "the card of the work {string} of {string} to mark by the {string} {string} links to the work {string} of " +
            "{string}"
    )
    fun linked(work: String, source: String, facet: String, value: String, other: String, otherSource: String) {
        val request = MarkingCardsRequest(facet, value, listOf(MarkingItem(source, idOf(source, work))))
        val card = marking.readMarkingCards(request).body!!.single()
        assertEquals(listOf(otherSource to idOf(otherSource, other)), card.linked.map { it.source to it.item })
    }
}
