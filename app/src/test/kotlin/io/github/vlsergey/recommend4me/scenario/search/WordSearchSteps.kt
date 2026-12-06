package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.search.SearchDocuments
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.wholly
import java.util.Locale
import kotlin.test.assertTrue
import org.springframework.context.i18n.LocaleContextHolder

/**
 * The works found by the words of a line — of their texts, of a tag the user gave one, found at once —, the likest
 * first; the line read as the interface's language. And the fingerprint of a work's document: read of a portion of
 * works, the same as its document's made one work at a time.
 */
class WordSearchSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val documents: SearchDocuments,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The works of the scenario are of English: the line read so. */
    @Given("the interface is in English") fun english() = LocaleContextHolder.setLocale(Locale.ENGLISH)

    @After fun languageBack() = LocaleContextHolder.resetLocaleContext()

    private fun found(type: String, line: String) =
        items.page(type, ItemQuery(search = line, sort = ItemSort.SCORE)).items.map { it.source to it.item }

    /** Among the works found: of the works so named the other scenarios' too, in the one application of the tests. */
    @Then("the works of {string} found by {string} include the work {string} of {string}")
    fun foundAmong(type: String, line: String, work: String, source: String) {
        val document = { documents.documents(stores.source(source)!!, listOf(idOf(source, work))).values.single() }
        val found = found(type, line)
        assertTrue(
            source to idOf(source, work) in found,
            "found $found, the document ${document().fields.map { it.key to it.values }}",
        )
    }

    @Then("the works of {string} found by {string} begin with the work {string} of {string}")
    fun foundFirst(type: String, line: String, work: String, source: String) =
        assertTrue(found(type, line).firstOrNull() == (source to idOf(source, work)), "found ${found(type, line)}")

    /** Each document made apart, as an update makes a few: what one reads of the others is not in it. */
    @Then("the fingerprints of the works of {string} read together are those of their documents made one by one")
    fun prints(source: String) {
        val s = stores.source(source)!!
        var told = ""
        val alike = inBackground {
            val read = documents.printsOf(s, wholly { s.items.keys(it) }.map { it.id }, s.hierarchies())
            val made = read.keys.associateWith { documents.documents(s, listOf(it.id), models = false).values.single() }
            told = "read $read, made ${made.mapValues { it.value.fingerprint }}"
            read.isNotEmpty() && made.mapValues { it.value.fingerprint } == read
        }
        assertTrue(alike, told)
    }
}
