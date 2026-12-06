package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CardPart
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.ItemRefs
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.api.model.PageRefinement
import io.github.vlsergey.recommend4me.item.CardsController
import io.github.vlsergey.recommend4me.item.ItemCards
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.versions
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse

/**
 * A page of the list (`listItems`): of a search, in versions as the search makes them, every one but the last telling
 * what the search still does; its cards as the index of the list holds them, what their sites' databases say and their
 * facets read apart (`readItemCards`, `readItemFacets`).
 */
class PageVersionSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val cards: ItemCards,
    private val filled: CardsController,
    private val indexing: ListIndexing,
) {
    /** The versions of the page the user asked for last, the last of them the page. */
    private var versions: List<ItemPage> = emptyList()

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    private fun ItemSummary.key() = ItemKey(source, item)

    private fun asked(query: ItemQuery, type: String) {
        LocaleContextHolder.setLocale(Locale.ENGLISH)
        val response = MockHttpServletResponse()
        items.listItems(type, query, response)
        assertEquals(MediaType.APPLICATION_NDJSON_VALUE, response.contentType?.substringBefore(';'))
        versions = items.versions(type, query)
    }

    @When("the user searches the works of {string} for {string}, the page coming in versions")
    fun searched(type: String, words: String) = asked(ItemQuery(search = words), type)

    @When("the user lists the works of {string} of the site {string}, {int} to a page")
    fun listed(type: String, source: String, limit: Int) =
        asked(ItemQuery(search = null, sources = listOf(source), limit = limit), type)

    /** Every version but the last says the step of the search at work after it; the last is the page itself. */
    @Then("every version but the last tells the step of the search still at work, the last none")
    fun refining() {
        assertTrue(versions.size >= 2, "versions ${versions.map { v -> v.items.map { it.item } }}")
        versions.dropLast(1).forEach {
            assertTrue(it.refining in setOf(PageRefinement.RERANKING, PageRefinement.PIECES), "${it.refining}")
        }
        assertNull(versions.last().refining)
    }

    @Then("the page comes whole at once") fun whole() = assertEquals(listOf(null), versions.map { it.refining })

    /** A work by its source and its number: the numbers are of each source's own, another's work may have the same. */
    @Then("the first version holds the work {string} of {string}")
    fun firstHolds(work: String, source: String) {
        val key = keyOf(source, work)
        assertTrue(versions.first().items.any { it.key() == key }, "${versions.first().items.map { it.key() }}")
    }

    @Then("every version's cards are as the index of the list holds them")
    fun asIndexed() = versions.forEach { v ->
        assertTrue(v.items.all { it.partial == CardPart.SITES && it.facets == null })
    }

    @Then("the last version shows what the search found in the work {string} of {string}")
    fun found(work: String, source: String) {
        val key = keyOf(source, work)
        assertTrue(versions.last().items.single { it.key() == key }.searchMatch != null)
    }

    /** As the background does a second after: of the other scenarios' works too. */
    @Given("the index of the list of {string} written of what changed")
    fun indexWritten(type: String) = inBackground { indexing.writeWaiting(type) }

    /**
     * A number the source does not declare is on no card: the index keeps it not, and it has no name to be shown by.
     */
    @Then("a number {string} the site gives the work {string} of {string} undeclared is on no card of it")
    fun undeclared(number: String, work: String, source: String) {
        val key = keyOf(source, work)
        stores.source(source)!!.items.setNumbers(key.id, mapOf(number to 1.0))
        assertTrue(number !in cards.ofSites(stores.typeOf(source), listOf(key)).single().numbers)
    }

    /** The cards of the page as the index holds them: the title, the numbers and the work, nothing of the sites. */
    @Then("the cards of the page of {string} are as the index of the list holds them")
    fun indexed(type: String) {
        val page = versions.single().items
        val whole = cards.cards(stores.type(type)!!, page.map { it.key() })
        assertEquals(whole.map { it.item }, page.map { it.item })
        page.zip(whole).forEach { (g, w) ->
            assertEquals(CardPart.SITES, g.partial)
            assertEquals(listOf(w.title, w.numbers, w.work), listOf(g.title, g.numbers, g.work))
            assertNull(g.url)
            assertNull(g.facets)
        }
    }

    /** The cards of the page read of their sites: whole but their facets; their facets read apart as whole. */
    @Then("the cards of the page of {string} read of their sites are whole, their facets read apart")
    fun readApart(type: String) {
        val page = versions.single().items
        val whole = cards.cards(stores.type(type)!!, page.map { it.key() })
        val asked = ItemRefs(page.map { ItemRef(it.source, it.item) })
        filled.readItemCards(type, asked).body!!.zip(whole).forEach { (s, w) ->
            assertEquals(CardPart.FACETS, s.partial)
            assertEquals(w.copy(facets = null, partial = CardPart.FACETS), s)
        }
        assertEquals(
            whole.map { Triple(it.source, it.item, it.facets) },
            filled.readItemFacets(type, asked).body!!.map { Triple(it.source, it.item, it.facets) },
        )
    }
}
