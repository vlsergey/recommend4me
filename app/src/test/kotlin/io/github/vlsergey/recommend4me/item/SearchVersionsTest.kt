package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.TwoSitesTestBase
import io.github.vlsergey.recommend4me.api.model.CardPart
import io.github.vlsergey.recommend4me.api.model.ItemPageVersion
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.PageRefinement
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse
import tools.jackson.databind.json.JsonMapper

/**
 * A page of the list answered in versions (`listItemVersions`): of a search as the search makes them; of every page,
 * its cards at a glance, then as their sites say them, then whole.
 */
class SearchVersionsTest : TwoSitesTestBase() {
    @Autowired lateinit var json: JsonMapper

    @Test
    fun `a search's page comes in versions, every one but the last telling what the search still does`() {
        LocaleContextHolder.setLocale(Locale.ENGLISH)
        // Words no other scenario's works say
        alpha("v1|Lanterns|lantern|A lamplighter mends the lanterns of the harbour||")
        alpha("v2|Harbour|harbour|Boats wait in the harbour for the tide||")
        background.run()
        val query = ItemQuery(search = "lamplighter lanterns")
        val response = MockHttpServletResponse()
        items.listItemVersions("books", query, response)
        assertEquals(MediaType.APPLICATION_NDJSON_VALUE, response.contentType?.substringBefore(';'))
        val versions =
            response.contentAsString
                .lines()
                .filter { it.isNotBlank() }
                .map { json.readValue(it, ItemPageVersion::class.java) }
        assertTrue(versions.size >= 2, "versions ${response.contentAsString}")
        // Every version but the last says the step at work after it; the last is the page itself, as asked whole
        versions.dropLast(1).forEach { assertTrue(it.refining != null, "a version before the last without a step") }
        assertNull(versions.last().refining)
        assertEquals(
            items.listItems("books", query).body!!.items.map { it.item },
            versions.last().items.map { it.item },
        )
        assertTrue(
            versions.first().items.any { it.item == idOf("alpha", "v1") },
            "first ${versions.first().items.map { it.item }}",
        )
    }

    @Test
    fun `a page's cards come at a glance of the index, then as their sites say them, then whole`() {
        LocaleContextHolder.setLocale(Locale.ENGLISH)
        alpha("g1|Glances|glance|A cartographer draws the glacier||")
        background.run()
        val query = ItemQuery(search = null, limit = 5)
        val response = MockHttpServletResponse()
        items.listItemVersions("books", query, response)
        val versions =
            response.contentAsString
                .lines()
                .filter { it.isNotBlank() }
                .map { json.readValue(it, ItemPageVersion::class.java) }
        assertEquals(
            listOf(PageRefinement.SITES, PageRefinement.FACETS, null),
            versions.map { it.refining },
            "versions ${response.contentAsString}",
        )
        val (glance, sited, whole) = versions
        val asked = items.listItems("books", query).body!!.items
        assertEquals(asked.map { it.item }, glance.items.map { it.item })
        // At a glance, of the index alone: the title and the numbers, nothing of the sites' databases
        glance.items.zip(asked).forEach { (g, w) ->
            assertEquals(CardPart.SITES, g.partial)
            assertEquals(w.title, g.title)
            assertEquals(w.numbers, g.numbers)
            assertEquals(w.work, g.work)
            assertNull(g.url)
            assertNull(g.facets)
        }
        // As the sites say them: whole but their facets
        sited.items.zip(asked).forEach { (s, w) ->
            assertEquals(CardPart.FACETS, s.partial)
            assertEquals(w.url, s.url)
            assertEquals(w.version, s.version)
            assertEquals(w.grade, s.grade)
            assertNull(s.facets)
        }
        assertEquals(asked, whole.items)
        assertTrue(whole.items.all { it.partial == null && it.facets != null })
    }
}
