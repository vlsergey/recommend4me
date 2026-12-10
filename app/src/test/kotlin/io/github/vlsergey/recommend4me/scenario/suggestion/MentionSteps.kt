package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.scenario.character.characterKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import kotlin.test.assertEquals

/** The passages of a work's own words naming a value of its facet, as the screen of a work quotes them. */
class MentionSteps(private val stores: Stores, private val suggestions: SuggestionsController) {

    /** The passages quoted, each with the names marked in it: of every one, its text and what is marked, by "|". */
    @Then("the passages of the work {string} of {string} naming the {string} {string} are, marked:")
    fun quoted(work: String, source: String, facet: String, value: String, expected: List<String>) {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        val quotes = suggestions.getMentions(source, id, facet, stores.characterKey(facet, value)).body!!
        assertEquals(
            expected,
            quotes.map { q ->
                (listOf(q.text) + q.highlights.map { q.text.substring(it.start, it.end) }).joinToString("|")
            },
        )
    }
}
