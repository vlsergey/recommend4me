package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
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
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.versions
import io.github.vlsergey.recommend4me.source.Stores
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
    private val filled: CardsController,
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
        if (query.search != null) {
            val total = items.countItems(type, query.copy(offset = 1, limit = 1)).body
            assertEquals(total, versions.last().total)
        }
    }

    /**
     * The search of the [type] by the [words], of a page as long as a page is let be: the reranker of the tests orders
     * the works by the length of what it reads of them, which no scenario's work outlasts every other scenario's in.
     */
    @When("the user searches the works of {string} for {string}, the page coming in versions")
    fun searched(type: String, words: String) = asked(ItemQuery(search = words, limit = LONGEST_PAGE), type)

    @When("the user lists the works of {string} of the site {string}, {int} to a page")
    fun listed(type: String, source: String, limit: Int) =
        asked(ItemQuery(search = null, sources = listOf(source), limit = limit), type)

    /**
     * The page as it came, a row a fact of it: its "versions" — "one", or "several", every one but the last telling the
     * step of the search still at work —; the work "<work> of <site>" its "first version holds" and its "last version
     * found in"; its "cards" "as the index holds them" (every version's) and "read of their sites" "whole but their
     * facets"; "the facets of <work> of <site> read apart" "hold "<value>"" — every card's read so —; "a number
     * "<number>" the site does not declare" "on no card of <work> of <site>".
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
                else -> cards(type, fact.orEmpty(), said)
            }
        }

    /** A fact of the page's cards, as [came] lists them. */
    private fun cards(type: String, fact: String, said: String) =
        when {
            fact == "cards" && said == "as the index holds them" -> versions.forEach { indexed(type, it) }
            fact == "cards read of their sites" && said == "whole but their facets" -> readApart(type)
            fact.startsWith("the facets of ") && fact.endsWith(" read apart") && said.startsWith("hold ") ->
                facetsApart(type, keyOf(fact.removePrefix("the facets of ").removeSuffix(" read apart")), said)
            fact.startsWith("a number ") && said.startsWith("on no card of ") ->
                undeclared(type, fact.split('"')[1], keyOf(said.removePrefix("on no card of ")))
            else -> error("no fact \"$fact\" of \"$said\" of a page")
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
            assertEquals(PageRefinement.RERANKING, it.refining)
        }
        assertNull(versions.last().refining)
    }

    /**
     * A number the site states and does not declare is on no card: the list has it not, nor the cards read of the
     * sites, nor the screen of the work — it has no name to be shown by.
     */
    private fun undeclared(type: String, number: String, key: ItemKey) {
        val read = filled.readItemCards(type, ItemRefs(listOf(ItemRef(key.source, key.id)))).body!!.single()
        assertTrue(number !in read.numbers, "the card read of its site: ${read.numbers}")
        val screen = items.getItem(key.source, key.id).body!!.summary
        assertTrue(number !in screen.numbers, "the screen of the work: ${screen.numbers}")
    }

    /**
     * The cards of a version as the index holds them: the title, the numbers and the work its sites say, nothing of the
     * sites read.
     */
    private fun indexed(type: String, version: ItemPage) {
        val page = version.items
        val read = filled.readItemCards(type, ItemRefs(page.map { ItemRef(it.source, it.item) })).body!!
        assertEquals(page.map { it.key() }, read.map { it.key() })
        page.zip(read).forEach { (g, r) ->
            assertEquals(CardPart.SITES, g.partial)
            assertEquals(listOf(r.title, r.numbers, r.work), listOf(g.title, g.numbers, g.work))
            assertNull(g.url)
            assertNull(g.facets)
        }
    }

    /** The cards of the page read of their sites: whole but their facets, as the screen of each work shows it. */
    private fun readApart(type: String) {
        val page = versions.last().items
        val read = filled.readItemCards(type, ItemRefs(page.map { ItemRef(it.source, it.item) })).body!!
        assertEquals(page.map { it.key() }, read.map { it.key() })
        read.forEach { s ->
            assertEquals(CardPart.FACETS, s.partial)
            assertNull(s.facets)
            val screen = items.getItem(s.source, s.item).body!!.summary
            assertEquals(listOf(screen.title, screen.url, screen.work), listOf(s.title, s.url, s.work))
        }
    }

    /**
     * The facets of the cards of the page and of the work [work] read apart, of every card; the work's holding
     * "<value>" ([said]).
     */
    private fun facetsApart(type: String, work: ItemKey, said: String) {
        val asked = (versions.last().items.map { it.key() } + work).distinct()
        val facets = filled.readItemFacets(type, ItemRefs(asked.map { ItemRef(it.source, it.id) })).body!!
        assertEquals(asked, facets.map { ItemKey(it.source, it.item) })
        val value = said.split('"')[1]
        val of = facets.single { ItemKey(it.source, it.item) == work }.facets
        assertTrue(of.any { f -> f.propertyValues.any { it.name == value } }, "the facets of $work hold $value: $of")
    }

    private companion object {
        /** The longest page the list gives ([io.github.vlsergey.recommend4me.item.ItemList]). */
        const val LONGEST_PAGE = 500
    }
}
