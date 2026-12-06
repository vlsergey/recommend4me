package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.database.WholeGrant
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.fulltext.FullTextNearest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.search.Search
import io.github.vlsergey.recommend4me.search.SearchPieces
import io.github.vlsergey.recommend4me.search.SearchResult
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
    /** What the last search found. */
    private var found: SearchResult? = null

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    /** The windows of the site's type nearest to the [line] by meaning, as the search reads them. */
    private fun nearest(source: String, line: String) =
        WholeReads.granted(WholeGrant.SEARCH_BY_MEANING) { reads ->
            meaning.nearest(reads, stores.typeOf(source), textVectors.query(line)!!)
        }

    @When("the user searches {string} for {string}, unreranked")
    fun searched(type: String, line: String) {
        found = search.search(type, line, "ru", rerank = false, learnt = false)!!
    }

    /** Found by meaning by the full-text vectors of the part's windows, the place of the line in it marked. */
    @Then("the work {string} of {string} is found by its part {string}, the words marked at {string}")
    fun foundBy(work: String, source: String, field: String, marked: String) {
        val key = keyOf(source, work)
        val found = found!!
        assertEquals(field, found.nearest[key]?.field)
        val place = assertNotNull(found.places[key])
        assertEquals(field, place.field)
        assertEquals(marked.split(", ").map { it.toInt() }, place.marked)
    }

    @Then("the pieces of the work {string} of {string} weigh more than those of the work {string}")
    fun above(work: String, source: String, other: String) {
        fun piecesOf(key: ItemKey) = found!!.features[key]?.get(SearchPieces.PIECES) ?: 0.0
        val above = piecesOf(keyOf(source, work))
        val below = piecesOf(keyOf(source, other))
        assertTrue(above > below, "$above against $below")
    }

    @Then("the window of the work {string} of {string} nearest by meaning to {string} reads it")
    fun reads(work: String, source: String, line: String) {
        val key = keyOf(source, work)
        val window = nearest(source, line).windows.first { it.key == key }
        val text = assertNotNull(windowTexts.of(listOf(window))[window])
        assertTrue(line in text, text)
    }

    @Then("the work {string} of {string} is found by meaning by {string}")
    fun foundByMeaning(work: String, source: String, line: String) {
        val key = keyOf(source, work)
        assertTrue(nearest(source, line).windows.any { it.key == key }, "found by meaning by $line")
    }

    @Then("the work {string} of {string} is not found by meaning by {string}")
    fun notFoundByMeaning(work: String, source: String, line: String) {
        val key = keyOf(source, work)
        assertTrue(nearest(source, line).windows.none { it.key == key }, "found by meaning by $line no more")
    }
}
