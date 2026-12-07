package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.database.WholeGrant
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.fulltext.FullTextNearest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.search.Search
import io.github.vlsergey.recommend4me.search.SearchPieces
import io.github.vlsergey.recommend4me.search.WindowTexts
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.textvector.TextVectors
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A search finding the works by the full-text vectors of their windows and reading their pieces (docs/search.md): the
 * work whose chapter says the line's words together above the one that says them apart, the place of them found; the
 * windows nearest read as the reranker reads them, of the chapter's own text.
 */
class MeaningSteps(
    private val stores: Stores,
    private val search: Search,
    private val meaning: FullTextNearest,
    private val textVectors: TextVectors,
    private val windowTexts: WindowTexts,
) {
    /** The key of the work its site names so, among the sites of the [type]. */
    private fun keyOf(type: String, work: String): ItemKey {
        val source = stores.type(type)!!.sources.firstOrNull { it.items.idOf(work) != null }
        assertNotNull(source, "a work $work of $type")
        return ItemKey(source.id, source.items.idOf(work)!!)
    }

    /** The windows of the [type] nearest to the [line] by meaning, as the search reads them. */
    private fun nearest(type: String, line: String) =
        WholeReads.granted(WholeGrant.SEARCH_BY_MEANING) { reads ->
            meaning.nearest(reads, stores.type(type)!!, textVectors.query(line)!!)
        }

    /**
     * What the search of the [type] by the [line] finds, not reranked, a row a work: whether it is "found by meaning",
     * by the full-text vectors of its windows; the part it is found "in", the place of the line in it — the words
     * "marked" at —; whether "its window nearest" "reads the line", of the chapter's own text; and the work its pieces
     * "weigh above".
     */
    @Then("the search of {string} by {string}, unreranked, finds:")
    fun finds(type: String, line: String, rows: DataTable) {
        val found = search.search(type, line, "ru", rerank = false, learnt = false)!!
        val windows = nearest(type, line).windows
        rows.asMaps().forEach { row ->
            val work = row.getValue("work")!!
            val key = keyOf(type, work)
            val window = windows.firstOrNull { it.key == key }
            assertEquals(row["found by meaning"] == "yes", window != null, "$work found by meaning by $line")
            row["in"]?.let { part ->
                assertEquals(part, found.nearest[key]?.field)
                val place = assertNotNull(found.places[key])
                assertEquals(part, place.field)
                assertEquals(row.getValue("marked")!!.split(", ").map { it.toInt() }, place.marked)
            }
            if (row["its window nearest"] == "reads the line") {
                val text = assertNotNull(windowTexts.of(listOf(window!!))[window])
                assertTrue(line in text, text)
            }
            row["its pieces weigh above"]?.let { other ->
                fun piecesOf(of: ItemKey) = found.features[of]?.get(SearchPieces.PIECES) ?: 0.0
                val (above, below) = piecesOf(key) to piecesOf(keyOf(type, other))
                assertTrue(above > below, "$above against $below")
            }
        }
    }
}
