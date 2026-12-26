package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jsoup.Jsoup
import org.springframework.web.client.RestClient

/** The extension finds on the site's pages what the application knows of them. */
class AffDecorTest {

    private val source = Aff(RestClient.create())
    private val decor = source.pageDecor
    private val database = AffDatabase()

    @AfterTest fun close() = database.close()

    private fun page(name: String) = javaClass.getResource("/source-aff/pages/$name")!!.readText()

    @Test
    fun `a work's page has the place of the panel and of the lines of tags`() {
        listOf("story.html", "chapter.html").forEach { name ->
            val doc = Jsoup.parse(page(name), "https://hp.adult-fanfiction.org/story.php?no=600100589")
            assertEquals(1, doc.select(decor.panelAfter!!).size, name)
            decor.facets.forEach { assertEquals(1, doc.select(it.after!!).size, "$name: ${it.after}") }
        }
    }

    @Test
    fun `every card of an author's page links to its work`() {
        val html = page("profile.html")
        val url = "https://members.adult-fanfiction.org/profile.php?id=1296995621&tab=stories-written&a=games"
        val context = MemorySourceContext()
        val captured = context.sitesOf(source.capture(CapturedPage(url, html, Instant.now()), database.of(context)))
        val cards = decor.cards!!
        val doc = Jsoup.parse(html, url)
        val linked =
            doc.select(cards.selector)
                .mapNotNull { it.selectFirst(cards.link)?.absUrl("href") }
                .mapNotNull(source::siteIdOf)
        assertEquals(6, captured.size)
        assertEquals(captured, linked)
        assertEquals(doc.select(cards.selector), doc.select(source.lateBlocks.single()))
    }

    @Test
    fun `every card of a list links to its work, and the list to its next page`() {
        val html = page("list.html")
        val url = "https://hp.adult-fanfiction.org/"
        val context = MemorySourceContext()
        val captured = context.sitesOf(source.capture(CapturedPage(url, html, Instant.now()), database.of(context)))
        val doc = Jsoup.parse(html, url)
        val cards = decor.cards!!
        val linked =
            doc.select(cards.selector)
                .mapNotNull { it.selectFirst(cards.link)?.absUrl("href") }
                .mapNotNull(source::siteIdOf)
        assertEquals(captured, linked)
        assertEquals(
            listOf("https://hp.adult-fanfiction.org/index.php?&page=2"),
            doc.select(decor.nextPage!!).map { it.absUrl("href") }.distinct(),
        )
    }

    @Test
    fun `an author's own page tells the author`() {
        assertEquals("1296842027", source.authorOf("https://members.adult-fanfiction.org/profile.php?id=1296842027"))
        assertEquals(null, source.authorOf("https://hp.adult-fanfiction.org/story.php?no=600100589"))
    }
}
