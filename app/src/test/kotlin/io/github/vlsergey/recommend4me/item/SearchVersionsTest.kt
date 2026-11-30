package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.TwoSitesTestBase
import io.github.vlsergey.recommend4me.api.model.CardPart
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.ItemRefs
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.api.model.PageRefinement
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse

/**
 * A page of the list (`listItems`): of a search, in versions as the search makes them, told apart by their works and
 * their order alone; its cards as the index of the list holds them, what their sites' databases say and their facets
 * read apart (`readItemCards`, `readItemFacets`).
 */
class SearchVersionsTest : TwoSitesTestBase() {
    @Autowired lateinit var cards: ItemCards
    @Autowired lateinit var filled: CardsController
    @Autowired lateinit var listIndexing: ListIndexing

    @Test
    fun `a search's page comes in versions, every one but the last telling what the search still does`() {
        LocaleContextHolder.setLocale(Locale.ENGLISH)
        // Words no other scenario's works say
        alpha("v1|Lanterns|lantern|A lamplighter mends the lanterns of the harbour||")
        alpha("v2|Harbour|harbour|Boats wait in the harbour for the tide||")
        background.run()
        val query = ItemQuery(search = "lamplighter lanterns")
        val response = MockHttpServletResponse()
        items.listItems("books", query, response)
        assertEquals(MediaType.APPLICATION_NDJSON_VALUE, response.contentType?.substringBefore(';'))
        val versions = items.versions("books", query)
        assertTrue(versions.size >= 2, "versions ${versions.map { v -> v.items.map { it.item } }}")
        // Every version but the last says the step of the search at work after it; the last is the page itself
        versions.dropLast(1).forEach {
            assertTrue(it.refining in setOf(PageRefinement.RERANKING, PageRefinement.PIECES), "${it.refining}")
        }
        assertNull(versions.last().refining)
        // A work by its source and its number: the numbers are of each source's own, another's work may have the same
        val v1 = ItemKey("alpha", idOf("alpha", "v1"))
        fun ItemSummary.isV1() = ItemKey(source, item) == v1
        assertTrue(
            versions.first().items.any { it.isV1() },
            "first ${versions.first().items.map { it.source to it.item }}",
        )
        // Every version's cards as the index of the list holds them, with what the search found in them
        versions.forEach { v -> assertTrue(v.items.all { it.partial == CardPart.SITES && it.facets == null }) }
        assertTrue(versions.last().items.single { it.isV1() }.searchMatch != null)
    }

    @Test
    fun `a page's cards come as the index holds them, what their sites say and their facets read apart`() {
        LocaleContextHolder.setLocale(Locale.ENGLISH)
        alpha("g1|Glances|glance|A cartographer draws the glacier||")
        background.run()
        // The index of the list written of what changed — of the other classes' works too, in the one application of
        // the tests —, as the background does a second after: what a card shows of it is then what its sites say
        inBackground { listIndexing.writeWaiting("books") }
        val query = ItemQuery(search = null, sources = listOf("alpha"), limit = 5)
        // Of a list not searched, the page alone
        val versions = items.versions("books", query)
        assertEquals(listOf(null), versions.map { it.refining })
        val glances = versions.single().items
        val type = stores.type("books")!!
        // A number the source does not declare is on no card: the index keeps it not, and it has no name to be shown by
        val g1 = idOf("alpha", "g1")
        stores.source("alpha")!!.items.setNumbers(g1, mapOf("undeclared" to 1.0))
        assertTrue("undeclared" !in cards.ofSites(type, listOf(ItemKey("alpha", g1))).single().numbers)
        val keys = glances.map { ItemKey(it.source, it.item) }
        val whole = cards.cards(type, keys)
        assertEquals(whole.map { it.item }, glances.map { it.item })
        // As the index holds them: the title and the numbers, nothing of the sites' databases
        glances.zip(whole).forEach { (g, w) ->
            assertEquals(CardPart.SITES, g.partial)
            assertEquals(w.title, g.title)
            assertEquals(w.numbers, g.numbers)
            assertEquals(w.work, g.work)
            assertNull(g.url)
            assertNull(g.facets)
        }
        val asked = ItemRefs(glances.map { ItemRef(it.source, it.item) })
        // As the sites say them: whole but their facets
        val sited = filled.readItemCards("books", asked).body!!
        sited.zip(whole).forEach { (s, w) ->
            assertEquals(CardPart.FACETS, s.partial)
            assertEquals(w.copy(facets = null, partial = CardPart.FACETS), s)
        }
        // Their facets, as the whole cards have them
        val facets = filled.readItemFacets("books", asked).body!!
        assertEquals(
            whole.map { Triple(it.source, it.item, it.facets) },
            facets.map { Triple(it.source, it.item, it.facets) },
        )
    }
}
