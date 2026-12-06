package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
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

    /** As the background does a second after: of the other scenarios' works too. */
    @Given("the index of the list of {string} written of what changed")
    fun indexWritten(type: String) = inBackground { indexing.writeWaiting(type) }

    /**
     * The page as it came, a row a fact of it: its "versions" — "one", or "several", every one but the last telling the
     * step of the search still at work —; the work "<work> of <site>" its "first version holds" and its "last version
     * found in"; its "cards" "as the index holds them" (every version's) and "read of their sites" "whole, their facets
     * apart"; "a number "<number>" the site does not declare" "on no card of <work> of <site>".
     */
    @Then("the page of the list of {string} came:")
    fun came(type: String, rows: DataTable) =
        rows.asLists().forEach { (fact, value) ->
            val said = value.orEmpty()
            when {
                fact == "versions" -> versions(said)
                fact == "first version holds" -> assertTrue(versions.first().items.any { it.key() == keyOf(said) })
                fact == "last version found in" ->
                    assertTrue(versions.last().items.single { it.key() == keyOf(said) }.searchMatch != null)
                fact == "cards" && said == "as the index holds them" -> versions.forEach { indexed(type, it) }
                fact == "cards read of their sites" && said == "whole, their facets apart" -> readApart(type)
                fact!!.startsWith("a number ") && said.startsWith("on no card of ") ->
                    undeclared(fact.split('"')[1], keyOf(said.removePrefix("on no card of ")))
                else -> error("no fact \"$fact\" of \"$said\" of a page")
            }
        }

    /** The work "<work> of <site>": the numbers are of each source's own, another's work may have the same. */
    private fun keyOf(work: String) = work.split(" of ").let { (siteId, source) -> keyOf(source, siteId) }

    /** The versions of the page: "one", the page whole at once, or "several". */
    private fun versions(count: String) =
        when (count) {
            "one" -> assertEquals(listOf(null), versions.map { it.refining })
            "several" -> refining()
            else -> error("no versions \"$count\" of a page")
        }

    /** Every version but the last says the step of the search at work after it; the last is the page itself. */
    private fun refining() {
        assertTrue(versions.size >= 2, "versions ${versions.map { v -> v.items.map { it.item } }}")
        versions.dropLast(1).forEach {
            assertTrue(it.refining in setOf(PageRefinement.RERANKING, PageRefinement.PIECES), "${it.refining}")
        }
        assertNull(versions.last().refining)
    }

    /**
     * A number the source does not declare is on no card: the index keeps it not, and it has no name to be shown by.
     */
    private fun undeclared(number: String, key: ItemKey) {
        stores.source(key.source)!!.items.setNumbers(key.id, mapOf(number to 1.0))
        assertTrue(number !in cards.ofSites(stores.typeOf(key.source), listOf(key)).single().numbers)
    }

    /** The cards of a version as the index holds them: the title, the numbers and the work, nothing of the sites. */
    private fun indexed(type: String, version: ItemPage) {
        val page = version.items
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
    private fun readApart(type: String) {
        val page = versions.last().items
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
