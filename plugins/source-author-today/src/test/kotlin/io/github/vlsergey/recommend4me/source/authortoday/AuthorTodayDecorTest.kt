package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jsoup.Jsoup

/** The extension finds on the site's pages what the application knows of them. */
class AuthorTodayDecorTest {

    private val source = AuthorToday()
    private val decor = source.pageDecor
    private val now = Instant.parse("2026-10-06T10:00:00Z")

    private fun page(name: String) = javaClass.getResource("/source-author-today/pages/$name")!!.readText()

    @Test
    fun `the addresses of a work's pages name the work`() {
        assertEquals("216859", source.siteIdOf("https://author.today/work/216859"))
        assertEquals("216859", source.siteIdOf("https://author.today/work/216859/reviews"))
        assertEquals("216859", source.siteIdOf("https://author.today/reader/216859/1960452"))
        assertEquals("216859", source.siteIdOf("https://author.today/work/216859?utm=x"))
        assertNull(source.siteIdOf("https://author.today/work/genre/fantasy"))
        assertNull(source.siteIdOf("https://author.today/review/913603"))
    }

    /** The block of comments the browser waits for is on a work's page, empty till the site loads it. */
    @Test
    fun `the blocks filled late are on a work's page`() {
        val doc = Jsoup.parse(page("work-661269.html"))
        source.lateBlocks.forEach { assertEquals(0, doc.selectFirst(it)!!.childrenSize(), it) }
    }

    @Test
    fun `a work's page shows its tags, its cover and the place of the panel`() {
        val html = page("work-216859.html")
        val context = MemorySourceContext()
        source.capture(CapturedPage("https://author.today/work/216859", html, now), context)
        val doc = Jsoup.parse(html, "https://author.today/work/216859")
        assertTrue(doc.select(decor.panelAfter!!).isNotEmpty())

        // The site's tags are its word, left alone; the work's tags go in one line right after them
        assertTrue(decor.facets.none { it.facet == AuthorToday.TAG })
        val tags = decor.facets.single { it.facet == Books.TAGS.key }
        val block = doc.select(tags.after!!)
        assertEquals(1, block.size)
        val shown = block.select("a").map { (it.attr("title").ifBlank { it.text() }).trim().lowercase() }
        // The site's tags kept: the ones of the block and its genres
        val genres =
            doc.select(".book-meta-panel .book-genres a[href^=/work/genre/]")
                .filter { "/all/" !in it.attr("href") }
                .map { it.text().trim().lowercase() }
        assertEquals(
            context.facets.getValue("216859").getValue(AuthorToday.TAG).sorted(),
            (shown + genres).distinct().sorted(),
        )

        val cover = doc.select(decor.pictures!!.selector).map { it.attr("src").substringBefore('?') }
        assertEquals(context.pictures.getValue("216859").filterNotNull(), cover)
    }

    @Test
    fun `the reviews of a page are the ones kept`() {
        val html = page("work-216859-reviews.html")
        val context = MemorySourceContext()
        source.capture(CapturedPage("https://author.today/work/216859", page("work-216859.html"), now), context)
        source.capture(CapturedPage("https://author.today/work/216859/reviews", html, now), context)
        val r = decor.reviews!!
        val ids = Jsoup.parse(html).select(r.selector).map { it.attr(r.idAttribute).removePrefix(r.idPrefix) }
        assertTrue(ids.isNotEmpty())
        assertEquals(context.reviews.getValue("216859").keys, ids.toSet())
    }

    @Test
    fun `every card of a list links to its work`() {
        val html = page("genre-fantasy.html")
        val context = MemorySourceContext()
        val captured =
            context.sitesOf(source.capture(CapturedPage("https://author.today/work/genre/fantasy", html, now), context))
        val doc = Jsoup.parse(html, "https://author.today/work/genre/fantasy")
        val cards = decor.cards!!
        val linked =
            doc.select(cards.selector)
                .mapNotNull { it.selectFirst(cards.link)?.absUrl("href") }
                .mapNotNull(source::siteIdOf)
        assertEquals(captured, linked)
    }

    @Test
    fun `a list's next page is its link onward, and none of its first page is backward`() {
        val doc = Jsoup.parse(page("genre-fantasy.html"), "https://author.today/work/genre/fantasy")
        val next = doc.select(decor.nextPage!!).map { it.absUrl("href") }.distinct()
        assertEquals(
            listOf("https://author.today/work/genre/fantasy?usingNeuralNetworks=any&eg=-&fnd=false&page=2"),
            next,
        )
    }

    @Test
    fun `an author's own page tells the author`() {
        assertEquals("lorem", source.authorOf("https://author.today/u/lorem"))
        assertEquals("lorem", source.authorOf("https://author.today/u/lorem/works"))
        assertEquals(null, source.authorOf("https://author.today/work/1"))
    }

    @Test
    fun `a chapter's page is of the reader of its work`() =
        assertEquals("https://author.today/reader/216859/1987", source.partUrl("216859", "1987"))

    @Test fun `a work's page names the work`() = assertEquals("216859", source.siteIdOf(source.itemUrl("216859")))
}
