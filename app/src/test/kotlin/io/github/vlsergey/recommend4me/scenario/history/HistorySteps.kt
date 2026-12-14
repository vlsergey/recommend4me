package io.github.vlsergey.recommend4me.scenario.history

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.HistoryEntry
import io.github.vlsergey.recommend4me.history.HistoryController
import io.github.vlsergey.recommend4me.scenario.item.InterestWords
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The user's history as its page lists it: the newest first, a page at a time. */
class HistorySteps(private val stores: Stores, private val history: HistoryController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * The first entries of the history, those the scenario made last, a row an entry: its "work" of its "site", its
     * "title" and its "mark" — "interesting" or "graded <grade>". Read at once, and an entry a page, each page telling
     * where the next goes on: the same.
     */
    @Then("the history begins with:")
    fun beginsWith(rows: DataTable) {
        val expected =
            rows.asMaps().map { row ->
                val (source, work) = row.getValue("site")!! to row.getValue("work")!!
                listOf(source, idOf(source, work), row.getValue("title"), row.getValue("mark"))
            }
        val entries = history.listHistory(expected.size, null).body!!.propertyEntries
        assertEquals(expected, entries.map { listOf(it.source, it.item, it.title, markOf(it)) })
        var next: String? = null
        entries.forEachIndexed { k, entry ->
            val page = history.listHistory(1, next).body!!
            assertEquals(entry.item, page.propertyEntries.single().item, "the entry $k read alone")
            if (k < entries.size - 1) next = assertNotNull(page.next, "a page follows")
        }
    }

    private fun markOf(entry: HistoryEntry) =
        when (entry.kind) {
            HistoryEntry.Kind.INTEREST -> InterestWords.wordOf(entry.interest, "none")
            HistoryEntry.Kind.GRADE -> "graded ${entry.grade}"
        }
}
