package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.PartData
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthorTodayCardsTest {
    private val source = AuthorToday()
    private val work = "/work/101"
    private val library = "/u/owner/library"
    private val at = Instant.parse("2026-01-03T00:00:00Z")

    private fun page(name: String, path: String, rereading: Boolean = false): CapturedPage {
        val html = javaClass.getResource("/source-author-today/pages/$name.html")!!.readText()
        return CapturedPage("https://author.today$path", html, at, rereading)
    }

    @Test
    fun `the mobile book gives its own details and chapters and leaves the slider aside`() {
        val context = MemorySourceContext()
        val page = page("mobile-work", work)
        val result = source.captureWithKeys(page, context)
        assertEquals(listOf("101"), context.sitesOf(result.items))
        assertEquals(setOf("101"), context.heads.keys.toSet())
        assertEquals("[Book]", context.heads.getValue("101").title)
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), context.heads.getValue("101").updatedAt)
        val facets = context.facets.getValue("101")
        assertEquals(listOf("author0"), facets["author"])
        assertEquals(listOf("in-progress"), facets["status"])
        assertEquals(listOf("301"), facets["series"])
        assertEquals(listOf("novel"), facets["form"])
        assertEquals(setOf("[tag]", "[genre]"), facets["tag"].orEmpty().toSet())
        assertFalse("adult" in facets)
        assertEquals(1234.0, context.numbers.getValue("101")["chars"])
        assertEquals("[Summary]", context.texts.getValue("101")["annotation"])
        assertEquals("[Notes]", context.texts.getValue("101")["notes"])
        assertEquals("https://cm.author.today/content/cover.jpg", context.pictures.getValue("101").single())
        assertEquals(listOf("401", "402"), context.items.contents(result.items.single()).map { it.id })
        assertTrue(context.signalValues.isEmpty())
        assertContains(result.keys, "x:card:101")
        assertContains(result.keys, "toc:101")
        assertEquals(result.keys, source.pageKeys(page))
    }

    @Test
    fun `a locked chapter leaves known chapters in place and the audio date stays out of the book`() {
        val context = MemorySourceContext()
        val id = context.items.upsert(ItemHead("101", work, "[Book]", updatedAt = Instant.EPOCH), at).id
        context.items.saveParts(id, listOf(PartData("403", 2, "[Known]", "[Text]")))
        val parsed = source.captureWithKeys(page("mobile-locked", work), context)
        assertEquals(Instant.EPOCH, context.heads.getValue("101").updatedAt)
        assertEquals(listOf("401", "402", "403"), context.items.contents(id).map { it.id })
        assertFalse("toc:101" in parsed.keys)
        assertContains(parsed.keys, "part:101:401")
        assertFalse("part:101:403" in parsed.keys)
    }

    @Test
    fun `the compact shelves give only the displayed books and explicit author links`() {
        val shelves =
            listOf(
                page("library-shelf", "$library/finished"),
                page("mobile-shelf", library),
                page("search-shelf", "/search"),
            )
        for (p in shelves) {
            val context = MemorySourceContext()
            val parsed = source.captureWithKeys(p, context)
            assertEquals(listOf("101", "102"), context.sitesOf(parsed.items))
            assertEquals("[Shelf 0]", context.heads.getValue("101").title)
            assertEquals("[Shelf 1]", context.heads.getValue("102").title)
            if (p.url.endsWith(library)) assertTrue(context.facets.isEmpty())
            else assertEquals(listOf("author0"), context.facets["101"]?.get("author"))
            assertTrue(context.signalValues.isEmpty())
            assertContains(parsed.keys, "x:card:102")
            assertEquals(parsed.keys, source.pageKeys(p))
        }
    }

    @Test
    fun `conflicting identities defer the whole page before writing even its first card`() {
        fun conflict(capture: CapturedPage, before: String, after: String) {
            val bad = CapturedPage(capture.url, capture.html.replace(before, after), at)
            val context = MemorySourceContext()
            assertFailsWith<PageNotReady> { source.captureWithKeys(bad, context) }
            assertTrue(context.heads.isEmpty())
            assertTrue(source.pageKeys(bad).isEmpty())
        }
        conflict(page("mobile-work", work), "workId: 101", "workId: 103")
        conflict(page("mobile-shelf", library), "data-work-id=\"102\"", "data-work-id=\"103\"")
        conflict(page("library-shelf", library), "id=\"work-102\"", "id=\"work-103\"")
    }

    @Test
    fun `recovering old cards imports missing books without reverting a newer one`() {
        val context = MemorySourceContext()
        val id = context.items.upsert(ItemHead("101", work, "[New]"), at.plusSeconds(1)).id
        context.items.setTexts(id, mapOf("annotation" to "[New]"))
        val book = source.captureWithKeys(page("mobile-work", work, rereading = true), context)
        assertEquals(listOf(id), book.items)
        assertEquals(source.pageKeys(page("mobile-work", work)), book.keys)
        val shelf = source.captureWithKeys(page("library-shelf", library, rereading = true), context)
        assertEquals(listOf("101", "102"), context.sitesOf(shelf.items))
        assertContains(shelf.keys, "x:card:101")
        assertContains(shelf.keys, "head:101")
        assertContains(book.keys, "part:101:401")
        assertFalse("part:101:401" in shelf.keys)
        assertContains(shelf.keys, "head:102")
        assertEquals("[New]", context.heads.getValue("101").title)
        assertEquals("[New]", context.texts.getValue("101")["annotation"])
        assertFalse("101" in context.facets)
    }
}
