package io.github.vlsergey.recommend4me.source.ficbook

import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import io.github.vlsergey.recommend4me.source.StoredItem
import io.github.vlsergey.recommend4me.source.Unavailable
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jsoup.Jsoup

class FicbookPagesTest {

    private val source = Ficbook()
    private val now = Instant.parse("2026-10-06T10:00:00Z")
    private val work = "019fc2ac-ce89-7afa-aab8-b51d74fc50f7"

    private fun page(name: String) = javaClass.getResource("/source-ficbook/pages/$name")!!.readText()

    @Test
    fun `the same cards under another profile or role cannot replace the original list`() {
        val html = page("profile-coauthor.html")
        fun keys(person: String, role: String) =
            source.pageKeys(CapturedPage("https://ficbook.net/authors/$person/profile/$role", html, now)).toSet()
        val roles = listOf("coauthor", "beta", "gamma", "works")
        for (role in roles) {
            val own = keys("4242", role)
            assertTrue((own - keys("4343", role)).isNotEmpty())
            for (other in roles - role) assertTrue((own - keys("4242", other)).isNotEmpty())
            assertEquals(own, keys("4242", "$role?p=1"))
        }
    }

    private fun capture(context: MemorySourceContext, url: String, name: String): List<String> {
        assertTrue(source.capturePatterns.any { it.matches(url) }, "$url is wanted")
        return context.sitesOf(source.capture(CapturedPage(url, page(name), now), context))
    }

    @Test
    fun `a missing page creates no work and an older copy cannot restore a known work`() {
        val context = MemorySourceContext()
        listOf("5852471", "11619102").forEach { id ->
            assertTrue(capture(context, "https://ficbook.net/readfic/$id", "missing.html").isEmpty())
            assertNull(context.items.idOf(id))
        }
        val url = "https://ficbook.net/readfic/8468796"
        val old = CapturedPage(url, page("8468796.html"), now)
        val id = source.capture(old, context).single()
        val item = StoredItem(id, "8468796", url, "Весеннее обострение", "", now, now)
        assertEquals(item, context.items.find(id))
        val text = context.parts.getValue("8468796").getValue("text")
        source.capture(CapturedPage(url, page("missing.html"), now.plusSeconds(1)), context)
        source.capture(old, context)
        assertEquals(item.copy(unavailable = Unavailable.NOT_FOUND), context.items.find(id))
        assertEquals(text, context.parts.getValue("8468796").getValue("text"))
        source.capture(CapturedPage(url, old.html, now.plusSeconds(2)), context)
        assertEquals(item, context.items.find(id))
    }

    @Test
    fun `the site's recommendations are a list of cards, every page of it`() {
        // The same cards as a fandom's list (article.fanfic-inline), checked on the page itself
        listOf("https://ficbook.net/recommendation", "https://ficbook.net/recommendation?p=2").forEach { url ->
            assertTrue(source.capturePatterns.any { it.matches(url) }, "$url is wanted")
        }
    }

    @Test
    fun `the cards of a list give the works, the promoted ones left out`() {
        val context = MemorySourceContext()
        assertEquals(
            listOf(work, "9876543"),
            capture(context, "https://ficbook.net/fanfiction/no_fandom/originals", "fandom-originals.html"),
        )
        assertEquals("Нас связали шрамами. Тихий дом (Том 1)", context.heads.getValue(work).title)
        assertEquals(Instant.parse("2026-08-03T21:00:00Z"), context.heads.getValue(work).updatedAt)
        val facets = context.facets.getValue(work)
        assertEquals(listOf("019492f9-69b1-7040-8a90-9de7e3cbb01e"), facets["author"])
        assertEquals(listOf("no_fandom/originals"), facets["fandom"])
        assertEquals(listOf("original"), facets["kind"])
        assertEquals(listOf("mixed"), facets["direction"])
        // The rating the site states: the age rating's, the one the site lets the work have and the work's own
        assertEquals(listOf("nc-17"), facets[AgeRating.SITE_KEY])
        assertEquals(listOf("finished"), facets["status"])
        assertEquals(listOf("28510"), facets["series"])
        assertTrue("19" in facets.getValue("tag"))
        assertEquals("Слоуберн", context.facetNames.getValue("tag")["19"])
        // Every entry of the line in one field: a pairing one whatever the order of its names, a
        // character alone as itself; the names stay as written
        assertEquals(
            listOf("авелин/брайан", "альфред/итан", "фрида", "сия", "терен", "бабушка рико"),
            facets["pairing"],
        )
        assertEquals("Брайан/Авелин", context.facetNames.getValue("pairing")["авелин/брайан"])
        assertEquals("Бабушка Рико", context.facetNames.getValue("pairing")["бабушка рико"])
        assertNull(facets["character"])
        assertTrue(context.texts.getValue(work).getValue(Ficbook.PAIRINGS_LINE).startsWith("Брайан/Авелин"))
        val numbers = context.numbers.getValue(work)
        assertEquals(mapOf("likes" to 2.0, "pages" to 180.0, "words" to 68967.0, "parts" to 20.0), numbers)
        assertTrue(context.texts.getValue(work).getValue("annotation").startsWith("Молодой хирург"))
        assertEquals(
            listOf("rouling_dzhoan___garri_potter".let { "books/$it" }, "anime_and_manga/naruto"),
            context.facets.getValue("9876543")["fandom"],
        )
        assertEquals(listOf("fanfiction"), context.facets.getValue("9876543")["kind"])
        assertEquals(Instant.parse("2026-08-02T14:55:00Z"), context.heads.getValue("9876543").updatedAt)
    }

    @Test
    fun `a work's page gives its header and table of contents`() {
        val context = MemorySourceContext()
        assertEquals(listOf(work), capture(context, "https://ficbook.net/readfic/$work", "readfic.html"))
        val texts = context.texts.getValue(work)
        assertEquals("Я вынашивала эту историю в своей голове около 20-ти лет.", texts["notes"])
        assertEquals("Посвящаю эту работу моему любимому дедушке.", texts["dedication"])
        assertEquals(listOf("019492f9-69b1-7040-8a90-9de7e3cbb01e"), context.facets.getValue(work)["author"])
        assertEquals(2.0, context.numbers.getValue(work)["comments"])
        val parts = context.parts.getValue(work)
        assertEquals(listOf("42501445", "42505773"), parts.keys.toList())
        assertEquals("1. Печенье и лекарства", parts.getValue("42501445").title)
        assertNull(parts.getValue("42501445").content)
        // The promoted work of the page is not one of the user's
        assertEquals(setOf(work), context.heads.keys)
    }

    /**
     * The site marks every person of a work's header: the author, the co-authors in a facet of their own — a part of
     * the authors, which the application reads as one —, the beta and the gamma, none of the authors — kept apart.
     */
    @Test
    fun `a work's co-authors are a part of its authors, its beta and gamma kept apart`() {
        fun person(id: String, name: String, mark: String) =
            """<div class="d-flex align-items-center gap-8"> <div class="avatar-cropper"> <a href="/authors/$id"> <img alt="$name"> </a> </div> <div class="d-flex flex-column align-items-start gap-4 text-n1"> <span class="d-inline-flex align-items-center flex-wrap gap-4"> <a href="/authors/$id" class="word-break">$name</a> </span> <span class="ds-badge ds-badge-regular">$mark</span> </div> </div>"""
        val html =
            Jsoup.parse(page("readfic.html"))
                .also { d ->
                    d.selectFirst(".fanfic-hat section.flex-wrap")!!
                        .append(person("111", "Lorem", "соавтор"))
                        .append(person("222", "Ipsum", "бета"))
                        .append(person("333", "Dolor", "гамма"))
                }
                .outerHtml()
        val context = MemorySourceContext()
        source.capture(CapturedPage("https://ficbook.net/readfic/$work", html, now), context)
        val facets = context.facets.getValue(work)
        assertEquals(listOf("019492f9-69b1-7040-8a90-9de7e3cbb01e"), facets["author"])
        assertEquals(listOf("111"), facets["coauthor"])
        assertEquals(listOf("222"), facets["beta"])
        assertEquals(listOf("333"), facets["gamma"])

        // A header of the author alone: the work has no co-author, no beta, no gamma
        source.capture(CapturedPage("https://ficbook.net/readfic/$work", page("readfic.html"), now), context)
        assertEquals(emptyList(), context.facets.getValue(work)["coauthor"].orEmpty())
        assertEquals(emptyList(), context.facets.getValue(work)["beta"].orEmpty())
    }

    /** A translation's translator is its author and its co-translators its co-authors, as the site marks them. */
    @Test
    fun `a translation's translators are its authors`() {
        fun person(id: String, name: String, mark: String) =
            """<div class="d-flex align-items-center gap-8"> <div class="d-flex flex-column align-items-start gap-4 text-n1"> <span class="d-inline-flex align-items-center flex-wrap gap-4"> <a href="/authors/$id" class="word-break">$name</a> </span> <span class="ds-badge ds-badge-regular">$mark</span> </div> </div>"""
        val html =
            Jsoup.parse(page("readfic.html"))
                .also { d ->
                    val people = d.selectFirst(".fanfic-hat section.flex-wrap")!!
                    people.children().remove()
                    people
                        .append(person("101", "Lorem", "переводчик"))
                        .append(person("102", "Ipsum", "сопереводчик"))
                        .append(person("103", "Dolor", "бета"))
                }
                .outerHtml()
        val context = MemorySourceContext()
        source.capture(CapturedPage("https://ficbook.net/readfic/$work", html, now), context)
        assertEquals(listOf("101"), context.facets.getValue(work)["author"])
        assertEquals(listOf("102"), context.facets.getValue(work)["coauthor"])
        assertEquals(listOf("103"), context.facets.getValue(work)["beta"])
    }

    /**
     * A profile's lists of the works its author co-wrote and beta-read: the cards as any list's, their author the
     * work's author alone; the profile's author added to the co-authors or the betas of each, as the header names them.
     */
    @Test
    fun `a profile's list of the works co-written or beta-read adds its author to each`() {
        val profile =
            """<div class="profile-header-body"><div class="d-flex"><span class="text-t1 text-bold word-break">Amet</span></div></div>"""
        fun list(kind: String) =
            Jsoup.parse(page("fandom-originals.html"))
                .also { it.body().prepend(profile) }
                .outerHtml()
                .let {
                    CapturedPage("https://ficbook.net/authors/4242/profile/$kind", it, now)
                }
        val context = MemorySourceContext()
        source.capture(list("coauthor"), context)
        source.capture(list("beta"), context)
        val facets = context.facets.getValue(work)
        assertEquals(listOf("019492f9-69b1-7040-8a90-9de7e3cbb01e"), facets["author"])
        assertEquals(listOf("4242"), facets["coauthor"])
        assertEquals(listOf("4242"), facets["beta"])
        assertEquals("Amet", context.facetNames.getValue("coauthor")["4242"])
        assertEquals(listOf("4242"), context.facets.getValue("9876543")["coauthor"])
    }

    /**
     * A work's page as the site shows it to a user logged in ([loggedIn]): the buttons of its header as they are on the
     * site, pressed or not.
     */
    private fun marked(loggedIn: Boolean, liked: Boolean, followed: Boolean, read: Boolean) =
        """
        <html><body>
        ${if (loggedIn) """<a href="/home/liked_fanfics">Понравившиеся работы</a>""" else ""}
        <h1 class="heading">Работа</h1>
        <section class="fanfic-hat"><div class="hat-actions-container"><div class="d-flex flex-wrap gap-8">
          <button type="button" class="ds-btn ds-btn-primary ds-btn-mini${if (liked) " ds-btn-success-filled" else ""} jsVueComponent"><svg class="ic_thumbs-up svg-icon"></svg><span>8</span></button>
          <button type="button" class="ds-btn ds-btn-primary ds-btn-mini${if (followed) " ds-btn-success-filled" else ""} jsVueComponent"><svg class="ic_star-empty svg-icon"></svg> 4</button>
        </div>
        <button type="button" class="ds-btn ds-btn-regular ds-btn-mini${if (read) " ds-btn-success" else ""} jsVueComponent"><svg class="${if (read) "ic_checkbox-checked2" else "ic_checkbox-unchecked2"} svg-icon"></svg> Прочитано</button>
        </div></section>
        </body></html>
    """
            .trimIndent()

    @Test
    fun `the user's marks of a work are its signals, read only of a user logged in`() {
        val context = MemorySourceContext()
        source.capture(
            CapturedPage(
                "https://ficbook.net/readfic/123",
                marked(loggedIn = true, liked = true, followed = false, read = true),
                now,
            ),
            context,
        )
        assertEquals(mapOf("123" to "yes"), context.withSignal("liked"))
        assertEquals(mapOf("123" to "yes"), context.withSignal("read"))
        assertEquals(emptyMap(), context.withSignal(Ficbook.SIGNAL_FOLLOWED))
        // Unread and unliked again: the signals go
        source.capture(
            CapturedPage(
                "https://ficbook.net/readfic/123",
                marked(loggedIn = true, liked = false, followed = true, read = false),
                now,
            ),
            context,
        )
        assertEquals(emptyMap(), context.withSignal("liked"))
        assertEquals(emptyMap(), context.withSignal("read"))
        assertEquals(
            mapOf("123" to "yes"),
            context.withSignal(Ficbook.SIGNAL_FOLLOWED),
        )
        // A page of no user says nothing of the marks: they stay
        source.capture(
            CapturedPage(
                "https://ficbook.net/readfic/123",
                marked(loggedIn = false, liked = false, followed = false, read = false),
                now,
            ),
            context,
        )
        assertEquals(
            mapOf("123" to "yes"),
            context.withSignal(Ficbook.SIGNAL_FOLLOWED),
        )
    }

    @Test
    fun `a part gives its text, and comments are the readers' opinions`() {
        val context = MemorySourceContext()
        capture(context, "https://ficbook.net/readfic/$work", "readfic.html")
        assertEquals(
            listOf(work),
            capture(context, "https://ficbook.net/readfic/$work/42501445#part_content", "part.html"),
        )
        val part = context.parts.getValue(work).getValue("42501445")
        assertEquals(0, part.position)
        assertEquals(
            "Дорога в небольшом поселении на пару сотен человек серая, каменистая и неприятная.\n" +
                "Но еще неприятнее была боль, создавшая в горле ком.\n\n— Доброе утро, — сказал он.",
            part.content,
        )

        capture(context, "https://ficbook.net/readfic/$work/comments", "comments.html")
        val comments = context.reviews.getValue(work)
        assertEquals(setOf("138019862", "138000001"), comments.keys)
        // A quote of another comment is not this one's words
        assertEquals(
            "Спасибо-спасибо-спасибо! Я очень рада, что вам понравилось) Приятного чтения!",
            comments.getValue("138019862").content,
        )
        assertEquals(Instant.parse("2026-09-01T09:15:00Z"), comments.getValue("138019862").postedAt)
    }

    @Test
    fun `the tag catalogue gives names and descriptions and a replay leaves newer values alone`() {
        val context = MemorySourceContext()
        val url = "https://ficbook.net/tags"
        val html = page("tag-catalogue.html")
        val parsed = source.captureWithKeys(CapturedPage(url, html, now), context)
        assertTrue(parsed.items.isEmpty())
        assertEquals(
            setOf("name:tag:101", "name:tag:102", "description:tag:101", "description:tag:102"),
            parsed.keys.toSet(),
        )
        assertEquals("Первая метка", context.facetNames.getValue("tag")["101"])
        assertEquals("Описание первой метки.", context.facetDescriptions.getValue("tag")["101"])
        assertEquals("Описание второй метки.", context.facetDescriptions.getValue("tag")["102"])
        assertNull(context.facetSynonyms["tag"])

        context.items.nameFacetValues("tag", mapOf("101" to "Новое имя"))
        context.items.describeFacetValues("tag", mapOf("101" to "Новое описание."))
        val replay = CapturedPage(url, html, now, rereading = true)
        assertEquals(parsed.keys, source.captureWithKeys(replay, context).keys)
        assertEquals(parsed.keys, source.pageKeys(replay))
        assertEquals("Новое имя", context.facetNames.getValue("tag")["101"])
        assertEquals("Новое описание.", context.facetDescriptions.getValue("tag")["101"])
    }

    @Test
    fun `a filtered catalogue gives the whole tag name across search highlights`() {
        val context = MemorySourceContext()
        capture(context, "https://ficbook.net/tags?title=Третья", "tag-catalogue-filtered.html")
        assertEquals("Третья метка", context.facetNames.getValue("tag")["103"])
        assertEquals("Описание третьей метки.", context.facetDescriptions.getValue("tag")["103"])
    }

    @Test
    fun `a tag's own page says what the tag means, the tag known by the id of its page`() {
        val context = MemorySourceContext()
        assertEquals(emptyList(), capture(context, "https://ficbook.net/tags/1682", "tag.html"))
        assertEquals("Hurt/Comfort", context.facetNames.getValue("tag")["1682"])
        assertEquals(
            "Работа сосредоточена на эмоциональных и/или физических страданиях одних персонажей " +
                "и заботе о них со стороны других персонажей.",
            context.facetDescriptions.getValue("tag")["1682"],
        )
        // The other names the page writes have no ids: the site's search of tags gives them
        assertNull(context.facetSynonyms["tag"])
        assertEquals("https://ficbook.net/tags/1682", source.valueUrl("tag", "1682", "Hurt/Comfort"))
    }

    @Test
    fun `a fandom's own page says what it is of, asked of the browser by its address`() {
        val context = MemorySourceContext()
        val key = "books/rouling_dzhoan___garri_potter"
        val url = "https://ficbook.net/fanfiction/$key"
        assertEquals(listOf(url), source.describing("fandom", listOf(key)).map { it.url })
        capture(context, url, "fandom.html")
        assertEquals(
            mapOf(key to "Rowling Joanne «Harry Potter» / Серия книг, 1997 - 2007"),
            context.facetDescriptions.getValue("fandom"),
        )
        // A page of the list of the originals has no such heading: nothing said of the fandom
        val other = MemorySourceContext()
        capture(other, "https://ficbook.net/fanfiction/no_fandom/originals", "fandom-originals.html")
        assertNull(other.facetDescriptions["fandom"])
    }

    @Test
    fun `a page of the site's catalogue of fandoms names and describes every fandom of its group`() {
        val context = MemorySourceContext()
        assertEquals(
            emptyList(),
            capture(context, "https://ficbook.net/fanfiction/musicals?p=19", "fandoms-catalogue.html"),
        )
        assertEquals(
            mapOf(
                "musicals/shurale" to "Шурале",
                "musicals/elizabet" to "Элизабет",
                "musicals/eljfijskaja_rukopisj__skazanie_na_vse_vremena" to
                    "Эльфийская рукопись: Сказание на все времена",
                "musicals/ja___edmon_dantes" to "Я - Эдмон Дантес",
            ),
            context.facetNames.getValue("fandom"),
        )
        assertEquals("Elisabeth / 1992-2016", context.facetDescriptions.getValue("fandom")["musicals/elizabet"])
        // A fandom's own page is no page of the catalogue: its links name nothing
        val other = MemorySourceContext()
        capture(other, "https://ficbook.net/fanfiction/books/rouling_dzhoan___garri_potter", "fandom.html")
        assertNull(other.facetNames["fandom"])
    }

    @Test
    fun `the site's search of tags, asked by the browser, says what the tag means — of its own name or a synonym`() {
        val harassment =
            "В работе описываются персонажи, совершающие нежелательные и как правило неоднократные действия сексуального характера в отношении других персонажей."
        // A tag known by its id by its own page; one known by the name alone by the search
        assertEquals(listOf("https://ficbook.net/tags/477"), source.describing("tag", listOf("477")).map { it.url })
        val asked = source.describing("tag", listOf("name:Харассмент", "name:Домогательства"))
        assertEquals(listOf(Ficbook.tagSearch("Харассмент"), Ficbook.tagSearch("Домогательства")), asked.map { it.url })
        assertEquals(mapOf("title" to "Харассмент"), asked.first().form)
        assertEquals(emptyList(), source.describing("pairing", listOf("x")))
        asked.forEach { wanted ->
            val context = MemorySourceContext()
            assertEquals(emptyList(), capture(context, wanted.url, "tags-search.json"))
            assertEquals(harassment, context.facetDescriptions.getValue("tag")["477"])
            // The tag found by its id, its synonyms by their names — their ids count the synonyms, not the tags: each a
            // tag of its own of the same thing
            assertEquals("Харассмент", context.facetNames.getValue("tag")["477"])
            assertEquals("Домогательства", context.facetNames.getValue("tag")["name:Домогательства"])
            assertNull(context.facetNames.getValue("tag")["611"])
            assertEquals(
                setOf(
                        "Домогательство",
                        "Склонение к сексу",
                        "Дискриминация",
                        "Домогательства",
                        "Сексуальное домогательство",
                        "Приставания",
                    )
                    .associate { "name:$it" to "477" },
                context.facetSynonyms.getValue("tag"),
            )
        }
        // A name the answer has no tag of: nothing said of it
        val other = MemorySourceContext()
        capture(other, Ficbook.tagSearch("романтика"), "tags-search.json")
        assertNull(other.facetDescriptions["tag"])
    }

    @Test
    fun `a card's cover is the picture's source of a wide screen, the size of the header's`() {
        val covers = "https://assets.teinon.net/fanfic-covers"
        val doc = Jsoup.parse(page("fandom-originals.html"))
        val card = doc.selectFirst("article.fanfic-inline")!!
        val id =
            card.selectFirst(".fanfic-inline-title a")!!.attr("href").substringAfter("/readfic/").substringBefore('?')
        card
            .selectFirst(".side-section")!!
            .append(
                """<a href="/readfic/$id"><picture class="fanfic-hat-cover-picture">""" +
                    """<source media="(max-width: 480px)" srcset="$covers/m_Y.webp">""" +
                    """<source media="(min-width: 481px)" srcset="$covers/d_Y.webp"><img src="$covers/m_Y.webp" alt="" width="180px"></picture></a>"""
            )
        val context = MemorySourceContext()
        source.capture(
            CapturedPage("https://ficbook.net/fanfiction/no_fandom/originals", doc.outerHtml(), now),
            context,
        )
        assertEquals(listOf("$covers/d_Y.webp"), context.pictures[id])
    }

    @Test
    fun `a work's cover is read of its header, as the site sends it and as the browser draws it`() {
        val url = "https://ficbook.net/readfic/$work"
        val covers = "https://assets.teinon.net/fanfic-covers"
        fun withCover(html: String) =
            Jsoup.parse(page("readfic.html"))
                .also { it.selectFirst(".fanfic-hat")!!.prependChild(Jsoup.parse(html).body().child(0)) }
                .outerHtml()
        val sent = MemorySourceContext()
        source.capture(
            CapturedPage(
                url,
                withCover(
                    """<fanfic-cover class="jsVueComponent" src-original="$covers/X.webp" """ +
                        """src-desktop="$covers/d_X.webp" src-mobile="$covers/m_X.webp"></fanfic-cover>"""
                ),
                now,
            ),
            sent,
        )
        assertEquals(listOf("$covers/d_X.webp"), sent.pictures[work])
        val drawn = MemorySourceContext()
        val picture =
            """<div class="jsVueComponent"><div class="fanfic-hat-cover"><picture class="fanfic-hat-cover-picture">""" +
                """<source media="(max-width: 650px)" srcset="$covers/m_X.webp"><img src="$covers/d_X.webp" alt="" width="200"></picture></div></div>"""
        source.capture(CapturedPage(url, withCover(picture), now), drawn)
        assertEquals(listOf("$covers/d_X.webp"), drawn.pictures[work])
        // The extension marks the cover of the header, not the covers of the other works' cards
        assertEquals(
            listOf("$covers/d_X.webp"),
            Jsoup.parse(withCover(picture)).select(source.pageDecor.pictures!!.selector).map { it.attr("src") },
        )
        // A work without a cover has none
        assertNull(
            MemorySourceContext()
                .also { source.capture(CapturedPage(url, page("readfic.html"), now), it) }
                .pictures[work]
        )
    }

    @Test
    fun `a work's page without its header changes nothing, a block of tags of a changed markup leaves the tags`() {
        val context = MemorySourceContext()
        val url = "https://ficbook.net/readfic/$work"
        capture(context, url, "readfic.html")
        val title = context.heads.getValue(work).title
        val texts = context.texts.getValue(work).toMap()
        val tags = context.facets.getValue(work).getValue("tag")
        assertTrue(texts.isNotEmpty() && tags.isNotEmpty())

        // An error page with a heading: no word of the work
        val noHeader = Jsoup.parse(page("readfic.html")).also { it.select(".fanfic-hat").remove() }.outerHtml()
        assertEquals(emptyList(), source.capture(CapturedPage(url, noHeader, now), context))
        assertEquals(title, context.heads.getValue(work).title)
        assertEquals(texts, context.texts.getValue(work).toMap())
        assertEquals(tags, context.facets.getValue(work).getValue("tag"))

        // The block of tags there, its links of another markup: the tags are not taken away
        val otherTags =
            Jsoup.parse(page("readfic.html"))
                .also { d -> d.select("a.tag").forEach { it.tagName("span").removeClass("tag") } }
                .outerHtml()
        source.capture(CapturedPage(url, otherTags, now), context)
        assertEquals(tags, context.facets.getValue(work).getValue("tag"))
    }

    @Test
    fun `a series' page gives its title, description and every work of it in its order`() {
        val context = MemorySourceContext()
        val works =
            listOf(
                "7194723",
                "7412901",
                "7890444",
                "8387412",
                "9021110",
                "10129384",
                "11851704",
                "019b5f41-2ae7-7952-bb86-204f7fe5123e",
                "019bdcf2-94ec-7af9-a408-42a474dd644d",
            )
        assertEquals(works, capture(context, "https://ficbook.net/series/20989", "series.html"))
        val series = context.series.getValue("20989")
        assertEquals("Гарри Поттер и Три Пожилых Леди", series.title)
        assertEquals("https://ficbook.net/series/20989", series.url)
        assertTrue(series.description!!.startsWith("Настоящая сила Британии"), series.description)
        assertEquals(null, series.status)
        assertEquals(works, series.works.map { context.siteOf(it.itemId) })
        assertTrue(series.whole)
        assertEquals(listOf("20989"), context.facets.getValue("7412901")["series"])
        // A page listing fewer works than it counts is not every work of the series
        val fewer = page("series.html").replace("В серии 9 работ", "В серии 40 работ")
        source.capture(CapturedPage("https://ficbook.net/series/20989", fewer, now), context)
        assertFalse(context.series.getValue("20989").whole)
    }

    @Test
    fun `an author's list of series gives each with its description and every work of it`() {
        val context = MemorySourceContext()
        // Of the works the list names, those written before: a work never seen is not of a series yet
        listOf("9265345", "10161264").forEach {
            context.items.upsert(ItemHead(it, "https://ficbook.net/readfic/$it", it), now)
        }
        capture(context, "https://ficbook.net/authors/3093607/series", "author-series.html")
        assertEquals(listOf("21006", "20989"), context.series.keys.toList())
        val first = context.series.getValue("21006")
        assertEquals("Привет", first.title)
        assertEquals("Короткая повесть в одном письме и одной случайной встрече", first.description)
        assertEquals(listOf("9265345", "10161264"), first.works.map { context.siteOf(it.itemId) })
        assertEquals(emptyList(), context.series.getValue("20989").works)
    }
}
