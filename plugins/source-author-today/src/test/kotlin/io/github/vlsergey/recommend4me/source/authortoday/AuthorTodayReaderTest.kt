package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.ParsedPage
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AuthorTodayReaderTest {
    private val source = AuthorToday()
    private val address = "https://author.today/reader/101"

    private fun fragment(name: String) =
        javaClass.getResource("/source-author-today/pages/reader-$name.html")!!.readText()

    private fun reject(html: String, url: String = address) {
        val context = MemorySourceContext()
        val page = CapturedPage(url, html, Instant.EPOCH)
        if ("[text]" in html) assertFailsWith<PageNotReady> { source.captureWithKeys(page, context) }
        else assertEquals(ParsedPage(emptyList()), source.captureWithKeys(page, context))
        assertTrue(context.heads.isEmpty())
        assertTrue(context.parts.isEmpty())
        assertTrue(source.pageKeys(page).isEmpty())
    }

    @Test
    fun `the open chapter of a book has the same number in the desktop and mobile readers`() {
        for (name in listOf("desktop", "mobile")) {
            val context = MemorySourceContext()
            val page = CapturedPage(address, fragment(name), Instant.EPOCH)
            val parsed = source.captureWithKeys(page, context)
            assertEquals(listOf("101"), context.sitesOf(parsed.items))
            assertEquals("[A]", context.heads.getValue("101").title)
            val part = context.parts.getValue("101").values.single()
            assertEquals("9013", part.id)
            assertEquals("[B]", part.title)
            assertEquals("[text]", part.content)
            assertContains(parsed.keys, "chapter:101:9013")
            assertContains(source.pageKeys(page), "chapter:101:9013")
        }
    }

    @Test
    fun `the reader switched chapters but the shared title and address still name the previous one`() {
        reject(fragment("switch"))
        reject(fragment("switch"), "$address/9013")
        val current = CapturedPage("$address/9042", fragment("switch"), Instant.EPOCH)
        assertContains(source.pageKeys(current), "chapter:101:9042")
        val context = MemorySourceContext()
        source.captureWithKeys(current, context)
        val recovery = CapturedPage(address, fragment("switch"), Instant.EPOCH, rereading = true)
        assertContains(source.captureWithKeys(recovery, context).keys, "x:reader:101:9042")
        assertEquals(setOf("9042"), context.parts.getValue("101").keys)
    }

    @Test
    fun `the desktop address must agree with the work and the unique active heading`() {
        val desktop = fragment("desktop")
        reject(desktop.replace("/reader/101/", "/reader/102/"))
        reject(desktop.replace("author.today", "example.org"))
        reject(desktop.replace("[D]", "[B]"))
        reject(desktop.replace("class=\"active\"", "class=\"\""))
        reject(desktop.replace("<h1>[B]", "<h1>[D]"))
        reject(desktop.replace("[text]", ""))
        reject(desktop, "$address/9012")
        reject(desktop.replace("<head>", "<head><link rel=\"canonical\" href=\"$address/9012\">"))
    }

    @Test
    fun `the mobile chapter menu needs one matching row of this work and one unambiguous number`() {
        val mobile = fragment("mobile")
        reject(mobile.replace("/work/101", "/work/102"))
        reject(mobile.replace("[D]", "[B]"))
        reject(mobile.replace("9012", "9013"))
        reject(mobile.replace("9013", "unknown"))
        reject(mobile.replace("value=\"9012\"", "value=\"9012\" selected"))
        reject(mobile.replace("<h1>[B]", "<h1>[D]"))
        reject(mobile, "$address/9012")
    }
}
