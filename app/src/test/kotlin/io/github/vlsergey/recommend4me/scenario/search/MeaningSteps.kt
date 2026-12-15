package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.PageRefinement
import io.github.vlsergey.recommend4me.api.model.SearchPassageShown
import io.github.vlsergey.recommend4me.api.model.SearchPlacesAsked
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.versions
import io.github.vlsergey.recommend4me.search.SearchPlacesController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A search finding the works by the full-text vectors of their windows (docs/search.md), as its page shows what it
 * found and then where the line is said in every work it shows by meaning, read by the pieces of the windows around the
 * passage as the interface asks for it: the work whose chapter says the line's words together above the one that says
 * them apart, the place of them found and marked in its snippet, the snippet of the chapter's own text.
 */
class MeaningSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val places: SearchPlacesController,
) {
    /** The key of the work its site names so, among the sites of the [type]. */
    private fun keyOf(type: String, work: String): ItemKey {
        val source = stores.type(type)!!.sources.firstOrNull { it.items.idOf(work) != null }
        assertNotNull(source, "a work $work of $type")
        return ItemKey(source.id, source.items.idOf(work)!!)
    }

    /**
     * What the search of the [type] by the [line] finds with no reranker, as the last version of its page shows it — of
     * a work shown by meaning, the place of the line the interface asks for then
     * ([SearchPlacesController.findSearchPlaces]) —, a row a work: whether it is "found"; the part it is found "in" and
     * the words "marked" there, wherever the snippet says them; whether its snippet "reads the line" as the chapter
     * says it; the work it stands "above".
     */
    @Then("the search of {string} by {string}, unreranked, finds:")
    fun finds(type: String, line: String, rows: DataTable) {
        val versions = items.versions(type, ItemQuery(search = line))
        assertTrue(versions.none { it.refining == PageRefinement.RERANKING }, "no reranker read the works found")
        val found = versions.last().items.map { ItemKey(it.source, it.item) to it }
        val at = found.map { it.first }
        val shown = found.mapNotNull { (key, card) ->
            card.searchMatch?.takeIf { it.byMeaning }?.let { SearchPassageShown(key.source, key.id, it.field, it.text) }
        }
        val places =
            places.findSearchPlaces(type, SearchPlacesAsked(line, shown)).body!!.associate {
                ItemKey(it.source, it.item) to it.match
            }
        rows.asMaps().forEach { row ->
            val work = row.getValue("work")!!
            val key = keyOf(type, work)
            val summary = found.firstOrNull { it.first == key }?.second
            val titles = found.map { it.second.title }
            assertEquals(row["found"] == "yes", summary != null, "$work found by $line among $titles")
            val match = places[key] ?: summary?.searchMatch
            row["in"]?.let { assertEquals(it, match?.field, "where $work is found") }
            row["marked"]?.let { marked ->
                // The places marked, wherever the snippet says the words: of the line's words and of them all
                val words = match!!.highlights.flatMap { match.text.substring(it.start, it.end).split(' ') }
                assertEquals(marked.split(' ').toSet(), words.toSet(), "the words of $work marked")
            }
            row["its snippet"]?.let {
                assertEquals("reads the line", it)
                assertTrue(line in match!!.text, "the snippet of $work: ${match.text}")
            }
            row["above"]?.let { other ->
                val below = at.indexOf(keyOf(type, other))
                assertTrue(below >= 0 && at.indexOf(key) < below, "$work above $other: $at")
            }
        }
    }
}
