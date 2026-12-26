package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.PartData
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.web.client.RestClient

/** The original reader address had no query. Its chapter can predate the capture of the work's card. */
class AffRereadingTest {
    private val source = Aff(RestClient.create())
    private val database = AffDatabase()
    private val memory = MemorySourceContext()
    private val context = database.of(memory)
    private val site = "hp-600100589"
    private val reader = "https://hp.adult-fanfiction.org/story.php"
    private val now = Instant.parse("2026-11-13T10:00:00Z")
    private val chapter = page("chapter.html")
    private val saved = CapturedPage(reader, chapter, now, rereading = true)

    @AfterTest fun close() = database.close()

    private fun page(name: String) = javaClass.getResource("/source-aff/pages/$name")!!.readText()

    private fun card(): Long {
        source.capture(CapturedPage("https://hp.adult-fanfiction.org/", page("list.html"), now), context)
        return assertNotNull(memory.items.idOf(site))
    }

    @Test
    fun `the saved chapter waits for its card and supplies only its own text once the card arrives`() {
        assertFailsWith<PageNotReady> { source.captureWithKeys(CapturedPage(reader, chapter, now), context) }
        assertFailsWith<PageNotReady> { source.captureWithKeys(saved, context) }
        assertNull(memory.items.idOf(site))
        val id = card()
        val head = memory.heads.getValue(site)
        val numbers = memory.numbers.getValue(site).toMap()
        val parsed = source.captureWithKeys(saved, context)
        assertEquals(listOf(id), parsed.items)
        assertTrue("chapter:$site:2" in parsed.keys)
        assertTrue("toc:$site" !in parsed.keys)
        assertEquals(mapOf("2" to true), memory.items.parts(id))
        assertEquals(head, memory.heads.getValue(site))
        assertEquals(numbers, memory.numbers.getValue(site))
    }

    @Test
    fun `the reader leaves newer chapter details and other chapters intact and never replaces a text`() {
        val id = card()
        val current = PartData("2", 7, "Revised chapter", null)
        val other = PartData("8", 8, "Later chapter", null)
        memory.items.saveParts(id, listOf(current, other), whole = true)
        val contents = memory.items.contents(id)
        source.captureWithKeys(saved, context)
        val text = memory.parts.getValue(site).getValue("2").content
        assertTrue(text.orEmpty().startsWith("Lorem ipsum"))
        assertEquals(contents, memory.items.contents(id))

        val newer = current.copy(content = "Revised text")
        memory.items.saveParts(id, listOf(newer))
        val unchanged = source.captureWithKeys(saved, context)
        assertEquals(listOf(id), unchanged.items)
        assertEquals(listOf("x:reader:$site:2"), unchanged.keys)
        assertEquals(newer, memory.parts.getValue(site).getValue("2"))
        assertEquals(contents, memory.items.contents(id))
        val fresh = CapturedPage(source.partUrl(site, "2"), chapter, now)
        assertTrue(source.pageKeys(fresh).containsAll(unchanged.keys))
    }

    @Test
    fun `a saved menu cannot restore a chapter taken off the site`() {
        val id = card()
        val second = PartData("2", 1, null, null)
        memory.items.saveParts(id, listOf(second))
        memory.items.saveParts(id, listOf(PartData("1", 0, null, null)), whole = true)
        val result = source.captureWithKeys(saved, context)
        assertEquals(listOf(id), result.items)
        assertEquals(listOf("1"), memory.items.contents(id).map { it.id })
        assertEquals(second, memory.parts.getValue(site).getValue("2"))
    }

    @Test
    fun `a saved page with its full address still reads the table of contents as before`() {
        val addressed = CapturedPage(source.partUrl(site, "2"), chapter, now, rereading = true)
        assertTrue(source.captureWithKeys(addressed, context).items.isEmpty())
        val id = card()
        val result = source.captureWithKeys(addressed, context)
        assertEquals(listOf(id), result.items)
        assertTrue("toc:$site" in result.keys)
        assertEquals(5, memory.items.contents(id).size)
    }
}
