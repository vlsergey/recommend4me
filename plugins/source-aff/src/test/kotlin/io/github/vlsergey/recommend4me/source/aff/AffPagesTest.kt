package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.web.client.RestClient

/**
 * The pages of the site read. Their prose — descriptions, chapters, disclaimers, reviews — is Lorem ipsum in the pages
 * kept for the tests, and the reviewers' names neutral: the structure is the site's, the words are not.
 */
class AffPagesTest {

    private val source = Aff(RestClient.create())
    private val now = Instant.parse("2026-11-13T10:00:00Z")
    private val database = AffDatabase()

    @AfterTest fun close() = database.close()

    /** A work of five chapters in the first page of the Harry Potter archive. */
    private val adversary = "hp-600100589"

    private fun page(name: String) = javaClass.getResource("/source-aff/pages/$name")!!.readText()

    private fun capture(context: MemorySourceContext, url: String, html: String): List<String> {
        assertTrue(source.capturePatterns.any { it.matches(url) }, "$url is wanted")
        return context.sitesOf(source.capture(CapturedPage(url, html, now), database.of(context)))
    }

    private fun list(context: MemorySourceContext, html: String = page("list.html")) =
        capture(context, "https://hp.adult-fanfiction.org/", html)

    @Test
    fun `the same archive links and works are described during capture and migration`() {
        val saved = CapturedPage("https://hp.adult-fanfiction.org/", page("list.html"), now)
        val parsed = source.captureWithKeys(saved, database.of(MemorySourceContext()))
        assertTrue(parsed.keys.any { it.startsWith("x:category:hp:") })
        assertTrue(parsed.keys.contains("head:$adversary"))
        assertEquals(source.pageKeys(saved).toSet(), parsed.keys.toSet())
    }

    @Test
    fun `the cards of an archive's list give the works whole`() {
        val context = MemorySourceContext()
        val read = list(context)
        assertEquals(18, read.size)
        assertEquals(adversary, read.first())
        val head = context.heads.getValue(adversary)
        assertEquals("Adversary", head.title)
        assertEquals("https://hp.adult-fanfiction.org/story.php?no=600100589", head.url)
        assertEquals(Instant.parse("2026-11-10T00:00:00Z"), head.updatedAt)
        val facets = context.facets.getValue(adversary)
        assertEquals(listOf("1296842027"), facets["author"])
        assertEquals(listOf("hp"), facets["archive"])
        assertEquals(listOf(UniverseFacets.FANFICTION), facets[UniverseFacets.KIND])
        assertEquals(listOf("hp/Harry Potter"), facets["fandom"])
        assertEquals("Harry Potter", context.facetNames.getValue("fandom")["hp/Harry Potter"])
        assertEquals(listOf("harry potter » het - male/female » hermione/voldemort"), facets["category"])
        assertEquals(listOf("hermione/voldemort"), facets["pairing"])
        assertEquals("Pairing: Hermione/Voldemort", context.texts.getValue(adversary)["pairingsLine"])
        // The node of the category and the code "MF" tell the same
        assertEquals(listOf(Books.Direction.HET.key), facets["direction"])
        assertEquals(listOf("Adult +"), facets[Aff.RATING])
        // "COMPLETE" is the status, no tag; a code is a tag told in full
        assertEquals(listOf(Books.Status.FINISHED.key), facets["status"])
        val tags = facets["tag"].orEmpty()
        assertTrue("complete" !in tags && "bdsm" in tags && "mf" in tags, "$tags")
        // Named by the short name the site tells a code by, told in full by its description
        assertEquals("M/F", context.facetNames.getValue("tag")["mf"])
        assertEquals("BDSM", context.facetNames.getValue("tag")["bdsm"])
        assertEquals("M/F - Het", context.facetDescriptions.getValue("tag")["mf"])
        assertEquals(5.0, context.numbers.getValue(adversary)["parts"])
        assertEquals(431.0, context.numbers.getValue(adversary)["views"])
        assertTrue(context.texts.getValue(adversary)["annotation"].orEmpty().startsWith("Lorem ipsum"))
    }

    @Test
    fun `a work's pages give its header, every chapter named and the text of the one each shows`() {
        val context = MemorySourceContext()
        // A work never seen by its card is not read of its page: what it is about is on its card alone
        assertEquals(emptyList(), capture(context, source.itemUrl(adversary), page("story.html")))
        list(context)
        assertEquals(listOf(adversary), capture(context, source.itemUrl(adversary), page("story.html")))
        assertEquals(listOf(adversary), capture(context, source.partUrl(adversary, "2"), page("chapter.html")))
        val parts = context.parts.getValue(adversary)
        assertEquals(listOf("1", "2", "3", "4", "5"), parts.values.sortedBy { it.position }.map { it.id })
        assertEquals("Unimportant", parts.getValue("1").title)
        assertEquals("Grand Entrance", parts.getValue("2").title)
        assertTrue(parts.getValue("1").content.orEmpty().startsWith("Lorem ipsum"))
        assertTrue(parts.getValue("2").content.orEmpty().startsWith("Lorem ipsum"))
        assertNull(parts.getValue("3").content)
        assertEquals(listOf("Adult +"), context.facets.getValue(adversary)[Aff.RATING])
    }

    @Test
    fun `a chapter captured at the bare story address belongs to the work named by the menus and reviews`() {
        val context = MemorySourceContext()
        val url = "https://hp.adult-fanfiction.org/story.php"
        val second = CapturedPage(url, page("chapter.html"), now)
        assertTrue(source.capture(second, database.of(context)).isEmpty())
        assertNull(context.items.idOf(adversary))
        list(context)
        for ((number, saved) in listOf("1" to CapturedPage(url, page("story.html"), now), "2" to second)) {
            val parsed = source.captureWithKeys(saved, database.of(context))
            assertEquals(listOf(adversary), context.sitesOf(parsed.items))
            assertEquals(listOf("chapter:$adversary:$number"), parsed.keys.filter { it.startsWith("chapter:") })
            assertTrue("x:reader:$adversary:$number" in parsed.keys)
            assertEquals(parsed.keys.toSet(), source.pageKeys(saved).toSet())
            assertTrue(context.parts.getValue(adversary).getValue(number).content.orEmpty().startsWith("Lorem ipsum"))
        }
    }

    @Test
    fun `neither a different work's address nor a different chapter's can take the displayed text`() {
        val context = MemorySourceContext()
        list(context)
        val other = "hp-600100280"
        assertTrue(context.items.idOf(other) != null)
        for (url in listOf(source.itemUrl(other), source.partUrl(adversary, "2"))) {
            val saved = CapturedPage(url, page("story.html"), now)
            assertTrue(source.captureWithKeys(saved, database.of(context)).items.isEmpty())
            assertTrue(source.pageKeys(saved).none { it.startsWith("chapter:") })
        }
        assertTrue(context.parts.isEmpty())
    }

    @Test
    fun `a work's page tells its place in the archive's tree, its fandom of it, as a card of the archive does`() {
        val context = MemorySourceContext()
        // Known by a card that tells no whole category: an author's
        context.items.upsert(ItemHead(adversary, source.itemUrl(adversary), "Adversary"), now)
        assertEquals(listOf(adversary), capture(context, source.itemUrl(adversary), page("story.html")))
        val facets = context.facets.getValue(adversary)
        assertEquals(listOf("harry potter » het - male/female » hermione/voldemort"), facets["category"])
        assertEquals(listOf("hp/Harry Potter"), facets["fandom"])
        assertEquals(listOf("hermione/voldemort"), facets["pairing"])
        assertEquals(listOf(Books.Direction.HET.key), facets["direction"])
    }

    @Test
    fun `the reviews of a work known are kept, each by its reviewer and time`() {
        val context = MemorySourceContext()
        list(context)
        val love = "hp-600100280"
        assertEquals(
            listOf(love),
            capture(context, "https://hp.adult-fanfiction.org/reviews.php?no=600100280", page("reviews.html")),
        )
        val reviews = context.reviews.getValue(love).values
        assertEquals(10, reviews.size)
        val first = reviews.first { it.author == "Reader 1" }
        assertEquals(Instant.parse("2023-04-20T00:00:00Z"), first.postedAt)
        assertTrue(first.content.startsWith("Lorem ipsum"))
    }

    @Test
    fun `an author's page gives the works they wrote, its cards of another markup`() {
        val context = MemorySourceContext()
        val url = "https://members.adult-fanfiction.org/profile.php?id=1296995621&tab=stories-written&a=games"
        val read = capture(context, url, page("profile.html"))
        assertEquals(6, read.size)
        val raider = "games-600091826"
        assertEquals(raider, read.first())
        assertEquals("BDSM Raider", context.heads.getValue(raider).title)
        assertEquals(Instant.parse("2026-03-12T00:00:00Z"), context.heads.getValue(raider).updatedAt)
        val facets = context.facets.getValue(raider)
        assertEquals(listOf("1296995621"), facets["author"])
        assertEquals("CrossroadsMk2", context.facetNames.getValue("author")["1296995621"])
        assertEquals(listOf("games"), facets["archive"])
        assertEquals(listOf(Books.Status.FINISHED.key), facets["status"])
        assertTrue("bdsm" in facets["tag"].orEmpty())
        // Its category by its last node alone: not written, the archive's card tells the whole of it
        assertNull(facets["category"])
        assertEquals(3.0, context.numbers.getValue(raider)["parts"])
        assertEquals(22372.0, context.numbers.getValue(raider)["views"])
        assertTrue(context.texts.getValue(raider)["annotation"].orEmpty().startsWith("Lorem ipsum"))
    }

    @Test
    fun `the site's legend names and describes every code it tells, one of no work and of no legend kept`() {
        // The filters of the advanced search as the site writes them: a title "Short - what it means" with the code
        val filter = { code: String, title: String ->
            """<div class="tag-filter-item"><label class="tag-filter-checkbox" title="$title">""" +
                """<input type="checkbox" name="tags[]" value="$code"><span>$code</span></label></div>"""
        }
        val html =
            "<html><body><form>" +
                filter("Angst", "Angst - Torment, anguish") +
                filter("Lorem", " Lorem - Ipsum dolor sit amet") +
                filter("WIP", "WIP - Work in progress") +
                "</form></body></html>"
        val context = MemorySourceContext()
        assertEquals(emptyList(), capture(context, "https://hp.adult-fanfiction.org/advancedsearch.php", html))
        // A code the code's own legend has not is named and described all the same; the status is no tag
        assertEquals(mapOf("angst" to "Angst", "lorem" to "Lorem"), context.facetNames.getValue("tag"))
        assertEquals("Lorem - Ipsum dolor sit amet", context.facetDescriptions.getValue("tag")["lorem"])
        assertTrue("wip" !in context.facetDescriptions.getValue("tag"))
    }

    @Test
    fun `the addresses of a work's pages name the work`() {
        assertEquals(adversary, source.siteIdOf("https://hp.adult-fanfiction.org/story.php?no=600100589"))
        assertEquals(adversary, source.siteIdOf("https://hp.adult-fanfiction.org/story.php?no=600100589&chapter=3"))
        assertEquals(adversary, source.siteIdOf("https://hp.adult-fanfiction.org/reviews.php?no=600100589&page=2"))
        assertEquals("anime2-24686", source.siteIdOf("https://anime2.adult-fanfiction.org/story.php?no=24686"))
        assertNull(source.siteIdOf("https://hp.adult-fanfiction.org/index.php?cat=3"))
        assertNull(source.siteIdOf("https://www.adult-fanfiction.org/"))
        assertTrue(source.capturePatterns.none { it.matches("https://www.adult-fanfiction.org/") })
    }

    @Test
    fun `a fandom's page is its category's a page linked, else its archive's`() {
        val context = MemorySourceContext()
        val fandom = "hp/Harry Potter"
        // Before the application is up no category is known
        assertEquals("https://hp.adult-fanfiction.org/", source.valueUrl("fandom", fandom, "Harry Potter"))
        source.start(database.of(context))
        assertEquals("https://hp.adult-fanfiction.org/", source.valueUrl("fandom", fandom, "Harry Potter"))
        // The archive's grid of its categories
        list(context)
        assertEquals("https://hp.adult-fanfiction.org/index.php?cat=3", source.valueUrl("fandom", fandom, ""))
        // A category's breadcrumbs and its subcategories, of a name every fandom has: of two pages, none chosen
        capture(context, "https://hp.adult-fanfiction.org/index.php?cat=4", category(4, "Harry Potter AU/AR", 51))
        assertEquals(
            "https://hp.adult-fanfiction.org/index.php?cat=4",
            source.valueUrl("fandom", "hp/Harry Potter AU/AR", ""),
        )
        capture(context, "https://hp.adult-fanfiction.org/index.php?cat=3", category(3, "Harry Potter", 47))
        assertEquals("https://hp.adult-fanfiction.org/", source.valueUrl("fandom", "hp/General", "General"))
        // Of another archive, never linked; a key of no archive has no page
        assertEquals("https://tv.adult-fanfiction.org/", source.valueUrl("fandom", "tv/Harry Potter", ""))
        assertNull(source.valueUrl("fandom", "Harry Potter", "Harry Potter"))
    }

    /** A category's page as the site makes it: its breadcrumbs, and the grid of its one subcategory "General". */
    private fun category(cat: Int, name: String, general: Int) =
        """
        <div class="breadcrumb">
          <a href="index.php">Home</a> <span class="breadcrumb-separator">&raquo;</span>
          <a href="index.php?cat=$cat">$name</a>
        </div>
        <div class="categories-grid">
          <div class="category-card"><a href="index.php?cat=$general"> General <span class="category-count">(25)</span></a></div>
        </div>
        """
            .trimIndent()
}
