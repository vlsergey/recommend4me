package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.source.Stores
import java.util.Locale
import kotlin.test.assertTrue
import org.springframework.context.i18n.LocaleContextHolder

/**
 * The works found by the words of a line — of their texts, of a tag the user gave one, found at once; of a text its
 * site changed, by its new words and not by its old —, the likest first; the line read as the interface's language.
 */
class WordSearchSteps(private val stores: Stores, private val items: ItemsController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The works of the scenario are of English: the line read so. */
    @Given("the interface is in English") fun english() = LocaleContextHolder.setLocale(Locale.ENGLISH)

    @After fun languageBack() = LocaleContextHolder.resetLocaleContext()

    /**
     * The works the search found, by relevance: every one of them, as the user scrolls down the list — the works of the
     * other scenarios, of the one application of the tests, found by the meaning of the tests' encoder may stand above
     * a work found by its words alone, a work of no text searched by meaning.
     */
    private fun found(type: String, line: String) =
        items.page(type, ItemQuery(search = line, sort = ItemSort.SCORE, limit = FOUND)).items.map {
            it.source to it.item
        }

    /** Among the works found: of the works so named the other scenarios' too, in the one application of the tests. */
    @Then("the works of {string} found by {string} include the work {string} of {string}")
    fun foundAmong(type: String, line: String, work: String, source: String) {
        val found = found(type, line)
        assertTrue(source to idOf(source, work) in found, "$work of $source among the works found: $found")
    }

    /** Not among the works found, whether by the words of the line or by its meaning. */
    @Then("the works of {string} found by {string} do not include the work {string} of {string}")
    fun notFound(type: String, line: String, work: String, source: String) {
        val found = found(type, line)
        assertTrue(source to idOf(source, work) !in found, "$work of $source among the works found: $found")
    }

    @Then("the works of {string} found by {string} begin with the work {string} of {string}")
    fun foundFirst(type: String, line: String, work: String, source: String) =
        assertTrue(found(type, line).firstOrNull() == (source to idOf(source, work)), "found ${found(type, line)}")

    private companion object {
        /** The most works a page of the list holds (ItemList.MAX_PAGE): as many as the search finds. */
        const val FOUND = 500
    }
}
