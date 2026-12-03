package io.github.vlsergey.recommend4me.scenario.history

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.HistoryEntry
import io.github.vlsergey.recommend4me.history.HistoryController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The user's history as its page lists it: the newest first, a page at a time. */
class HistorySteps(private val stores: Stores, private val history: HistoryController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The first entries of the history: those the scenario made last stand first. */
    private fun first() = history.listHistory(2, null).body!!.propertyEntries

    @Then("the history begins with the mark of interest of {string} of {string} titled {string}")
    fun beginsWithMark(work: String, source: String, title: String) {
        val entry = first()[0]
        assertEquals(
            listOf<Any?>(HistoryEntry.Kind.INTEREST, source, idOf(source, work), title, true),
            listOf(entry.kind, entry.source, entry.item, entry.title, entry.interesting),
        )
    }

    @Then("the history goes on with the grade {int} of {string} of {string} titled {string}")
    fun goesOnWithGrade(grade: Int, work: String, source: String, title: String) {
        val entry = first()[1]
        assertEquals(
            listOf<Any?>(HistoryEntry.Kind.GRADE, source, idOf(source, work), title, grade),
            listOf(entry.kind, entry.source, entry.item, entry.title, entry.grade),
        )
    }

    @Then("the history read an entry a page goes from {string} of {string} on to {string} of {string}")
    fun paged(first: String, firstSource: String, second: String, secondSource: String) {
        val page = history.listHistory(1, null).body!!
        assertEquals(idOf(firstSource, first), page.propertyEntries.single().item)
        val next = assertNotNull(page.next, "a page follows")
        assertEquals(idOf(secondSource, second), history.listHistory(1, next).body!!.propertyEntries.single().item)
    }
}
