package io.github.vlsergey.recommend4me.source.f95zone

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThreadPageParserTest {

    private fun page(name: String) = ThreadPageParser.parse(javaClass.getResource("/threads/$name.html")!!.readText())

    @Test
    fun `labels with the colon inside the bold text split the post into sections`() {
        val page = page("317174")

        assertEquals(listOf(7 to "Ren'Py"), page.prefixes)
        assertTrue("point & click" in page.tags)
        assertTrue(page.overview!!.startsWith("Sit Amet lorem ipsum dolor sit amet"))
        assertTrue(page.overview!!.endsWith("eu fugiat nulla pariatur."))
        assertEquals("AI CG, Animated, Male Protagonist, Romance, Point & Click, Real porn", page.genre)
        assertTrue(page.changelog!!.contains("Adipiscing elit sed do"))
        assertTrue(page.changelogLatest!!.startsWith("Caput Unum - v1.0"))
        assertTrue(page.developerNotes!!.startsWith("Caput unum lorem ipsum dolor sit amet."))
        assertFalse(page.developerNotes!!.contains("DOWNLOAD"))
        assertFalse(page.developerNotes!!.contains("MEGA"))
        assertEquals("No", page.attributes["Censored"])
        assertEquals("Windows", page.attributes["OS"])
        assertEquals("English", page.attributes["Language"])
        assertFalse(page.spoilersHidden)
    }

    @Test
    fun `overview spoilers and nested changelog spoilers are taken apart`() {
        val page = page("210009")

        assertTrue(page.overview!!.contains("Labore Universe"))
        assertFalse(page.overview!!.contains("Aliqua"))
        assertTrue(page.overviewSpoilers!!.contains("Aliqua"))
        assertFalse(page.overview!!.contains("Thread Updated"))
        assertEquals("Windows, Mac, Linux, Android", page.attributes["OS"])
        assertEquals("0.18 Public", page.attributes["Version"])
        assertTrue(page.genre!!.contains("NTR Avoidable"))

        val latest = page.changelogLatest!!
        assertTrue(latest.startsWith("v0.18Public"), latest)
        assertTrue(latest.contains("587 lorem ipsum dolor"))
        assertTrue(latest.contains("ut enim ad minim 250s"))
        assertFalse(latest.contains("v0.17Public"))
        assertFalse(latest.contains("635 lorem ipsum"))
        assertTrue(page.changelog!!.contains("635 lorem ipsum"))
        assertTrue(page.changelog!!.contains("Prima editio"))

        assertTrue(page.developerNotes!!.contains("ut labore et dolore"))
        assertFalse(page.developerNotes!!.contains("Win/Linux"))

        assertEquals(4.35, page.ratingAverage)
        assertEquals(1234, page.ratingCount)
        assertEquals(87, page.reviewCount)
    }

    @Test
    fun `a page without the rating header has no rating`() {
        val page = page("317174")
        assertNull(page.ratingAverage)
        assertNull(page.ratingCount)
        assertNull(page.reviewCount)
    }

    @Test
    fun `spoilers of a guest page are reported as hidden`() {
        val page = page("29654-guest")

        assertEquals(listOf(13 to "VN", 7 to "Ren'Py"), page.prefixes)
        assertTrue(page.spoilersHidden)
        assertNull(page.genre)
        assertNull(page.changelog)
        assertNull(page.changelogLatest)
        val overview = assertNotNull(page.overview)
        assertTrue(overview.contains("Amica ut labore et dolore magna aliqua"), overview)
        assertFalse(overview.contains("Amica:"))
        assertEquals("Windows, Linux, Mac, Android", page.attributes["OS"])
    }

    @Test
    fun `compact html can be parsed again with the same result`() {
        val first = page("210009")
        val second = ThreadPageParser.parse(first.compactHtml)
        assertEquals(first.copy(compactHtml = ""), second.copy(compactHtml = ""))
    }

    @Test
    fun `the download block is dropped, even inside a bold block with other text`() {
        // As thread 159108 has it: "DOWNLOAD" a span inside one bold block with the line before
        // it and the first platform; the platforms then follow as labels
        val page =
            ThreadPageParser.parse(
                """
                <html><body><article class="message-body"><div class="bbWrapper">
                <b>Overview</b>: A story.<br>
                <b>OS</b>: Windows<br>
                <b>Developer Notes</b>: Thank you.<br>
                <div style="text-align: center"><br>
                <b><span>For Android please follow <a href="https://example.org/help">this guide</a>.</span><br>
                <br>
                <span style="font-size: 22px">DOWNLOAD</span><br>
                <span>Win/Linux</span></b><span>: <a href="https://mega.nz/x">MEGA</a> - <a href="https://pixeldrain.com/x">PIXELDRAIN</a></span><br>
                <b>Mac</b>: <a href="https://mega.nz/y">MEGA</a> - <a href="https://buzzheavier.com/y">BUZZHEAVIER</a><br>
                <b>Android (v5-25-19)</b>: <a href="https://mega.nz/z">MEGA</a> - <a href="https://mixdrop.co/z">MIXDROP</a>
                </div>
                </div></article></body></html>
                """
                    .trimIndent()
            )

        assertEquals("A story.", page.overview)
        assertEquals("Thank you.\n\nFor Android please follow this guide.", page.developerNotes)
        assertEquals(mapOf("OS" to "Windows"), page.attributes)
    }

    @Test
    fun `the rating is the header's, not the first one of the sidebar`() {
        // Logged in, f95zone renders the thread's rating as a widget in the header; the sidebar's
        // lists of other threads come first in the page and carry rating rows of their own
        val page =
            ThreadPageParser.parse(
                """
                <html data-logged-in="true"><body>
                <div class="block-body"><div class="structItem"><div class="structItem-extraInfo">
                  <span class="ratingStarsRow"><span class="ratingStars bratr-rating" title="4.70 star(s)"></span>
                  <span class="ratingStarsRow-text">1,845 Votes</span></span>
                </div></div></div>
                <div class="p-title-pageAction">
                  <select name="rating" class="br-select input" data-initial-rating="3.6"
                    data-vote-content="&lt;div title=&quot;Members who rated this thread&quot;&gt;26 Votes&lt;/div&gt;">
                    <option value="1">Terrible</option>
                  </select>
                </div>
                <article class="message-body"><div class="bbWrapper"><b>Overview</b>: A story.</div></article>
                </body></html>
                """
                    .trimIndent()
            )
        assertEquals(3.6, page.ratingAverage)
        assertEquals(26, page.ratingCount)
        assertFalse(page.headerOutdated)

        // The compact copy keeps the widget, and reads the same
        val again = ThreadPageParser.parse(page.compactHtml)
        assertEquals(3.6, again.ratingAverage)
        assertEquals(26, again.ratingCount)
        assertFalse(again.headerOutdated)
    }

    @Test
    fun `a compact copy of the old kind has no rating and asks to be downloaded again`() {
        val page =
            ThreadPageParser.parse(
                """
                <html><body>
                <div class="p-title-pageAction"><span class="ratingStarsRow"><span class="ratingStars bratr-rating" title="4.70 star(s)"></span>
                <span class="ratingStarsRow-text">1,845 Votes</span></span></div>
                <article class="message-body"><div class="bbWrapper"><b>Overview</b>: A story.</div></article>
                </body></html>
                """
                    .trimIndent()
            )
        assertNull(page.ratingAverage)
        assertNull(page.ratingCount)
        assertTrue(page.headerOutdated)
        assertEquals("A story.", page.overview)
    }
}
