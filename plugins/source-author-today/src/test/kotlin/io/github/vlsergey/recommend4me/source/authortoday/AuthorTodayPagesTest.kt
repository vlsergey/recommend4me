package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.source.AuthorRole
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jsoup.Jsoup

class AuthorTodayPagesTest {

    private val source = AuthorToday()
    private val now = Instant.parse("2026-10-06T10:00:00Z")

    private fun page(name: String) = javaClass.getResource("/source-author-today/pages/$name")!!.readText()

    private fun capture(context: MemorySourceContext, url: String, html: String): List<String> {
        assertTrue(source.capturePatterns.any { it.matches(url) }, "$url is wanted")
        return context.sitesOf(source.capture(CapturedPage(url, html, now), context))
    }

    @Test
    fun `the cards of a genre give the works`() {
        val context = MemorySourceContext()
        val ids = capture(context, "https://author.today/work/genre/fantasy", page("genre-fantasy.html"))
        assertTrue(ids.size >= 20, "${ids.size} cards")
        val head = context.heads.getValue("661269")
        assertEquals("Ученик Белого Дьявола - 9", head.title)
        assertEquals(Instant.parse("2026-10-05T22:57:15.913Z"), head.updatedAt)
        val facets = context.facets.getValue("661269")
        assertEquals(listOf("siu_tower_of_god"), facets["author"])
        assertEquals("Джон Голд", context.facetNames.getValue("author")["siu_tower_of_god"])
        assertEquals(listOf("novel"), facets["form"])
        // The genres the site's tags, by their names
        assertEquals(setOf("попаданцы в магические миры", "уся", "боевая фантастика"), facets["tag"].orEmpty().toSet())
        assertEquals("Уся", context.facetNames.getValue("tag")["уся"])
        // Not filed under "Фанфик": an original work
        assertEquals(listOf("original"), facets["kind"])
        // A fan fiction of the list is one
        assertTrue(
            context.facets.values.any { it["tag"].orEmpty().contains("фанфик") && it["kind"] == listOf("fanfiction") }
        )
        assertEquals(listOf("in-progress"), facets["status"])
        assertEquals(listOf("54335"), facets["series"])
        // The card's "18+" a flag kept as the site gives it: the age ratings it lets the work have are read of it
        assertEquals(listOf("no"), facets[AuthorToday.ADULT])
        assertEquals(listOf("yes"), context.facets.getValue("657555")[AuthorToday.ADULT])
        assertEquals(null, facets[AgeRating.SITE_KEY])
        val numbers = context.numbers.getValue("661269")
        assertEquals(95898.0, numbers["chars"])
        assertEquals(14811.0, numbers["views"])
        assertEquals(1278.0, numbers["likes"])
        assertEquals(289.0, numbers["comments"])
        assertTrue(context.texts.getValue("661269").getValue("annotation").startsWith("Тайна южного берега Дуата"))
        assertEquals(
            listOf("https://cm.author.today/content/2026/10/02/8c93cd9c617e493aab150ac8eaa5c6ed.jpg"),
            context.pictures["661269"],
        )
        // A guest's page says nothing of the user's library
        assertTrue(context.signalValues.isEmpty())
    }

    @Test
    fun `a work's page gives its tags, notes and table of contents`() {
        val context = MemorySourceContext()
        assertEquals(listOf("661269"), capture(context, "https://author.today/work/661269", page("work-661269.html")))
        val facets = context.facets.getValue("661269")
        assertTrue("выживание" in facets.getValue("tag"), facets.toString())
        // Its series, and its number there: "#9"
        assertEquals(listOf("54335"), facets["series"])
        assertEquals(9, context.seriesPlaces.getValue("54335")["661269"])
        // The genres after the tags of the block
        val tags = facets.getValue("tag")
        assertEquals(listOf("уся", "попаданцы в магические миры", "боевая фантастика"), tags.takeLast(3))
        assertEquals(1279.0, context.numbers.getValue("661269")["likes"])
        val texts = context.texts.getValue("661269")
        assertTrue(texts.getValue("annotation").startsWith("Тайна южного берега"))
        assertTrue(texts.getValue("notes").startsWith("- График выкладки"), texts["notes"])
        val parts = context.parts.getValue("661269")
        // The locked fourth chapter has no address and is not a part
        assertEquals(listOf("6337965", "6344849", "6362286"), parts.keys.toList())
        assertEquals("Глава 1. Прикрывая тылы", parts.getValue("6337965").title)
        assertNull(parts.getValue("6337965").content)
        assertEquals(emptySet(), context.partsTakenOff.getValue("661269"))
        // The table of contents is every chapter the work has: one it no longer names is taken off the site
        val fewer = Regex("<li[^>]*>(?:(?!</li>).)*?/reader/661269/6362286.*?</li>", RegexOption.DOT_MATCHES_ALL)
        capture(context, "https://author.today/work/661269", page("work-661269.html").replace(fewer, ""))
        assertEquals(setOf("6362286"), context.partsTakenOff.getValue("661269"))
        // A card of the work read later adds nothing of its genres and takes none of its tags away
        capture(context, "https://author.today/work/genre/fantasy", page("genre-fantasy.html"))
        assertEquals(tags, context.facets.getValue("661269").getValue("tag"))
    }

    @Test
    fun `reviews come as excerpts and are completed by their own pages`() {
        val context = MemorySourceContext()
        capture(context, "https://author.today/work/216859", page("work-216859.html"))
        capture(context, "https://author.today/work/216859/reviews", page("work-216859-reviews.html"))
        val excerpt = context.reviews.getValue("216859").getValue("913603")
        assertEquals("Владислав Мкртчьян", excerpt.author)
        assertTrue(excerpt.content.endsWith("..."), excerpt.content)
        assertEquals(12, context.reviews.getValue("216859").size)

        capture(context, "https://author.today/review/913603", page("review-913603.html"))
        val whole = context.reviews.getValue("216859").getValue("913603").content
        assertTrue(whole.length > excerpt.content.length * 2, "${whole.length}")
        // The list read again does not cut the review back to its excerpt
        capture(context, "https://author.today/work/216859/reviews", page("work-216859-reviews.html"))
        assertEquals(whole, context.reviews.getValue("216859").getValue("913603").content)
    }

    @Test
    fun `the reader gives the text of a chapter once it is loaded`() {
        val context = MemorySourceContext()
        val empty =
            "<html><head><title>" +
                "Книга Ученик Белого Дьявола - 9, Глава 1. Прикрывая тылы, Джон Голд читать онлайн" +
                "</title></head>" +
                "<body><div id=\"reader\"><div id=\"text-container\" class=\"text-container\"></div></div></body></html>"
        assertEquals(emptyList(), capture(context, "https://author.today/reader/661269/6337965", empty))
        val loaded =
            empty.replace(
                "<div id=\"text-container\" class=\"text-container\"></div>",
                "<div id=\"text-container\" class=\"text-container\"><h1>Глава 1. Прикрывая тылы</h1>" +
                    "<p><em>55 сутки, север Дуата</em></p><p>Гуам давно меня заметил.</p></div>",
            )
        assertEquals(listOf("661269"), capture(context, "https://author.today/reader/661269/6337965", loaded))
        // The reader before the work's page: the work is named after the page's title
        assertEquals("Ученик Белого Дьявола - 9", context.heads.getValue("661269").title)
        val part = context.parts.getValue("661269").getValue("6337965")
        assertEquals("Глава 1. Прикрывая тылы", part.title)
        assertEquals("55 сутки, север Дуата\n\nГуам давно меня заметил.", part.content)
        // "Read" opens the reader at the work alone: the chapter is the one its canonical address names
        val first =
            loaded
                .replace("<head>", "<head><link rel=\"canonical\" href=\"https://author.today/reader/661269/6337966\">")
                .replace("Гуам давно меня заметил.", "Первая глава.")
        assertEquals(listOf("661269"), capture(context, "https://author.today/reader/661269", first))
        val firstPart = context.parts.getValue("661269").getValue("6337966")
        assertEquals("55 сутки, север Дуата\n\nПервая глава.", firstPart.content)
        // No canonical address of a chapter of the work: no chapter
        assertEquals(emptyList(), capture(context, "https://author.today/reader/661269", loaded))
    }

    @Test
    fun `a work downloaded whole gives its chapters their texts when its sections are the work's chapters`() {
        val context = MemorySourceContext()
        val download = "https://author.today/work/download?id=216859&type=fb2&trial=False&withoutImages=False"
        // A book of a work not known: nothing
        assertEquals(emptyList(), capture(context, download, page("download-216859.fb2")))
        capture(context, "https://author.today/work/216859", page("work-216859.html"))
        // One section's title not its chapter's: nothing is guessed
        assertEquals(emptyList(), capture(context, download, page("download-216859-other.fb2")))
        assertTrue(context.parts.getValue("216859").values.all { it.content == null })
        // Another format: not read
        assertEquals(emptyList(), capture(context, download.replace("fb2", "epub"), page("download-216859.fb2")))
        assertEquals(listOf("216859"), capture(context, download, page("download-216859.fb2")))
        val parts = context.parts.getValue("216859")
        assertEquals(11, parts.values.count { it.content != null })
        assertEquals(
            "Первая строка главы «Глава 2».\n\nВторая строка: выделено, и дальше.\n\nСтрока стиха",
            parts.getValue("1943436").content,
        )
        // The notes' body is no chapter
        assertFalse(parts.values.any { it.content.orEmpty().contains("Примечание") })
    }

    @Test
    fun `a logged-in page gives the user's own marks`() {
        val context = MemorySourceContext()
        val html =
            page("work-661269.html")
                .replace("""<a href="#" onclick="app.showLoginModal();">""", """<a href="/account/my-page">""")
                .replace("state: 'None'", "state: 'Reading'")
                .replace("voteId: null", "voteId: 123")
        capture(context, "https://author.today/work/661269", html)
        assertEquals("reading", context.signalValues["661269" to "shelf"])
        assertEquals(null, context.signalValues["661269" to "read"])
        assertEquals("yes", context.signalValues["661269" to "liked"])
        assertNotNull(context.heads["661269"])
        // The shelf of the finished is the standard "read" too
        capture(context, "https://author.today/work/661269", html.replace("state: 'Reading'", "state: 'Finished'"))
        assertEquals("finished", context.signalValues["661269" to "shelf"])
        assertEquals("yes", context.signalValues["661269" to "read"])
    }

    /**
     * The block of comments the site loads after the page: closed to all but the author's friends — 1, open — 0; not
     * loaded yet, or a guest's — nothing, whatever was read before staying.
     */
    @Test
    fun `a work's block of comments tells whether they are closed`() {
        val context = MemorySourceContext()
        val url = "https://author.today/work/661269"
        fun withComments(inner: String) =
            Jsoup.parse(page("work-661269.html")).also { it.selectFirst("#commentsAsync")!!.html(inner) }.outerHtml()
        fun closed() = context.numbers.getValue("661269")["commentsClosed"]

        capture(context, url, page("work-661269.html"))
        assertNull(closed())
        capture(
            context,
            url,
            withComments("<div id=\"root-reply-placeholder\"><comment-form-v1></comment-form-v1></div>"),
        )
        assertEquals(0.0, closed())
        capture(
            context,
            url,
            withComments(
                "<div class=\"tag-box mb-lg\"><p> Лорем Ипсум разрешила комментировать это произведение только своим " +
                    "друзьям. </p></div>"
            ),
        )
        assertEquals(1.0, closed())
        capture(
            context,
            url,
            withComments(
                "<div class=\"alert alert-success mb-lg\"><p>Только зарегистрированные пользователи могут оставлять " +
                    "комментарии.</p></div>"
            ),
        )
        assertEquals(1.0, closed())
        capture(context, url, page("work-661269.html"))
        assertEquals(1.0, closed())
    }

    @Test
    fun `a work's page without the block of tags or the tab of texts leaves them as they were`() {
        val context = MemorySourceContext()
        val url = "https://author.today/work/661269"
        capture(context, url, page("work-661269.html"))
        val tags = context.facets.getValue("661269").getValue("tag")
        val texts = context.texts.getValue("661269").toMap()
        assertTrue(tags.isNotEmpty() && texts.isNotEmpty())

        val changed =
            Jsoup.parse(page("work-661269.html"))
                .also { it.select(".book-meta-panel .tags, #tab-annotation").remove() }
                .outerHtml()
        assertEquals(listOf("661269"), capture(context, url, changed))
        assertEquals(tags, context.facets.getValue("661269").getValue("tag"))
        assertEquals(texts, context.texts.getValue("661269").toMap())
    }

    @Test
    fun `a series' page gives its title, status, dates, description and every work of it numbered`() {
        val context = MemorySourceContext()
        capture(context, "https://author.today/work/series/30377", page("series-30377.html"))
        val series = context.series.getValue("30377")
        assertEquals("Вперед в прошлое", series.title)
        assertEquals("https://author.today/work/series/30377", series.url)
        assertEquals("in-progress", series.status)
        assertEquals(Instant.parse("2023-10-02T21:04:09.57Z"), series.begunAt)
        assertEquals(Instant.parse("2026-11-07T21:15:07.7972251Z"), series.updatedAt)
        assertTrue(series.description!!.startsWith("Все ли, что делается, - к лучшему?"), series.description)
        assertEquals(22, series.works.size)
        assertEquals("300411" to 1, series.works.first().let { context.siteOf(it.itemId) to it.position })
        assertEquals((1..22).toList(), series.works.map { it.position })
        assertTrue(series.whole)
        // A page of a series of several pages, 30 works a page, is not every work of it
        val paged =
            page("series-30377.html")
                .replace(
                    "</body>",
                    "<ul class=\"pagination\"><li class=\"active\"><a>1</a></li>" +
                        "<li><a href=\"/work/series/30377?page=2\">2</a></li></ul></body>",
                )
        capture(context, "https://author.today/work/series/30377?page=1", paged)
        assertFalse(context.series.getValue("30377").whole)
        assertEquals(22, context.series.getValue("30377").works.size)
        // A series of two authors
        capture(context, "https://author.today/work/series/61877", page("series-61877.html"))
        val other = context.series.getValue("61877")
        assertEquals("Поступь гнева", other.title)
        assertEquals("in-progress", other.status)
        assertEquals(Instant.parse("2026-10-25T20:34:42.587Z"), other.begunAt)
    }

    @Test
    fun `an author's list of series gives each with its status, description and every work of it in its order`() {
        val context = MemorySourceContext()
        // Of the works the list names, those written before: a work never seen is not of a series yet
        listOf("639991", "650808").forEach {
            context.items.upsert(ItemHead(it, "https://author.today/work/$it", it), now)
        }
        capture(context, "https://author.today/u/denratmanov/series", page("user-series.html"))
        assertEquals(listOf("59008", "40669", "32216", "30377", "25283"), context.series.keys.toList())
        val first = context.series.getValue("59008")
        assertEquals("Миллениум", first.title)
        assertEquals("in-progress", first.status)
        assertTrue(first.description!!.startsWith("Твое рождение было ошибкой"), first.description)
        assertEquals(listOf("639991", "650808"), first.works.map { context.siteOf(it.itemId) })
        assertEquals("finished", context.series.getValue("32216").status)
        assertEquals(emptyList(), context.series.getValue("30377").works)
        // The menu of the author's page counts the author's works, the extension finds the count by its place
        assertEquals(mapOf("denratmanov" to mapOf(AuthorRole.AUTHOR to 49)), context.authorWorks)
        val shown = AuthorToday().pageDecor.authorCounts.single()
        assertEquals(AuthorToday.AUTHOR, shown.facet)
        assertEquals(listOf("49"), Jsoup.parse(page("user-series.html")).select(shown.selector).map { it.text() })
    }
}
