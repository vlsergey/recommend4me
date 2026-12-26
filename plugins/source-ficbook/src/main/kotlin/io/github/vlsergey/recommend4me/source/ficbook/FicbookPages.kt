package io.github.vlsergey.recommend4me.source.ficbook

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.ParsedPage
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.Unavailable
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.ANNOTATION
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.AUTHOR
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.BASE
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.BETA
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.COAUTHOR
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.DEDICATION
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.GAMMA
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.LIKES
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.NOTES
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.ONLY_PART
import io.github.vlsergey.recommend4me.source.ficbook.FicbookFields.Companion.AUTHOR_ID
import io.github.vlsergey.recommend4me.source.ficbook.FicbookFields.Companion.cover
import io.github.vlsergey.recommend4me.source.ficbook.FicbookFields.Companion.pictured
import java.net.URI
import java.time.Instant
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Reads the pages of ficbook.net and writes what they say: the cards of a list (a fandom, a tag, a search, a
 * collection), a work's header and table of contents, the text of a part, the comments; and what the site's tags mean
 * ([FicbookTagMeanings]) and what its fandoms are of ([FicbookFandoms]).
 */
class FicbookPages(private val context: SourceContext, private val cardRead: (String) -> Unit = {}) {

    private val items = context.items
    private val fields = FicbookFields(items)
    private val meanings = FicbookTagMeanings(items)
    private val series = FicbookSeries(items)
    private val fandoms = FicbookFandoms(items)
    private val menu = FicbookProfileMenu(context)
    private val comments = FicbookComments(items)

    /** The works the page wrote, by their numbers. */
    fun read(page: CapturedPage): List<Long> {
        val path = runCatching { URI(page.url).path }.getOrDefault("")
        if (path == TAG_SEARCH) {
            meanings.tagSearch(page)
            return emptyList()
        }
        val doc = Jsoup.parse(page.html, page.url)
        if (path == "/tags" || path == "/tags/") meanings.catalogue(doc, page.rereading)
        val touched = LinkedHashSet<Long>()
        touched += cards(doc, page.capturedAt)
        PROFILE_LIST.matchEntire(path)?.let { m -> profileList(doc, m, touched) }
        if (path.startsWith(PROFILE)) menu.read(doc)
        TAG_PAGE.matchEntire(path)?.groupValues?.get(1)?.let { meanings.tagPage(doc, it) }
        FANDOM_PAGE.matchEntire(path)?.groupValues?.get(1)?.let { fandoms.page(doc, it) }
        CATALOGUE.matchEntire(path)?.groupValues?.get(1)?.let { fandoms.catalogue(doc, it) }
        // A series' own page, and an author's list of series: after the cards, whose works they list
        FicbookSeries.SERIES.matchEntire(path)?.groupValues?.get(1)?.let { series.page(doc, it) }
        if (AUTHOR_SERIES.matches(path)) series.list(doc)
        READFIC.matchEntire(path)?.let { m -> touched += workPage(doc, m, page.capturedAt) }
        return touched.toList()
    }

    private fun missing(doc: Document): Boolean =
        doc.selectFirst(".error-message .error-txt h1")?.text() == "404 — Страница не найдена" &&
            doc.selectFirst(".cat-img img[alt=404]") != null

    /**
     * A work's own page [m] — the work's, a part's, its comments — written: the work's number; none of a page that told
     * nothing.
     */
    private fun workPage(doc: Document, m: MatchResult, now: Instant): List<Long> {
        val site = m.groupValues[1]
        val rest = m.groupValues[2]
        // A missing chapter or comments page says nothing about the work.
        if (rest.isEmpty() && missing(doc)) {
            return listOfNotNull(items.idOf(site)?.also { items.availability(it, Unavailable.NOT_FOUND, now) })
        }
        val read =
            when {
                rest.isEmpty() -> work(doc, site, now)?.also { items.availability(it, null, now) }
                rest.all { it.isDigit() } -> part(doc, site, rest, now)
                else -> null
            }
        // The comments of a work known
        val commented = items.idOf(site)?.takeIf { comments.read(doc, it) }
        return listOfNotNull(read, commented).distinct()
    }

    /**
     * A profile's list [m] of the works its author co-wrote, beta-read or gamma-read: the author — named as the
     * profile's header names them — added to the co-authors, the betas or the gammas of every work of its cards
     * ([works]); a card names the work's author alone.
     */
    private fun profileList(doc: Document, m: MatchResult, works: Collection<Long>) {
        val facet = PROFILE_FACETS.getValue(m.groupValues[2])
        val name = doc.selectFirst(".profile-header-body .text-bold")?.text()?.trim()?.ifEmpty { null }
        val person = FacetValue(m.groupValues[1], name)
        // Added after those the work has of the facet, kept as they are
        works.forEach { id ->
            val previous = items.facets(id)[facet].orEmpty().map { FacetValue(it) }
            PageContents.merge(items, id, facet, previous + person, listOf(person))
        }
    }

    // --- Cards of a list ---

    private fun cards(doc: Document, now: Instant): List<Long> =
        doc.select("article.fanfic-inline").mapNotNull { card ->
            val link = card.selectFirst(".fanfic-inline-title a[href^=/readfic/]") ?: return@mapNotNull null
            val site = workId(link.attr("href")) ?: return@mapNotNull null
            val title =
                link.text().trim().ifEmpty {
                    return@mapNotNull null
                }
            val info =
                card.select("dl.fanfic-inline-info").associate { dl ->
                    dl.selectFirst("dt")?.text()?.trim()?.removeSuffix(":").orEmpty() to dl.selectFirst("dd")
                }
            val updated =
                info.entries.firstOrNull { it.key.startsWith("Дата") }?.value?.text()?.let { PageText.russianDate(it) }
            val id = items.upsert(ItemHead(site, "$BASE/readfic/$site", title, updatedAt = updated), now).id
            cardRead(site)
            fields.badges(id, card.selectFirst(".fanfic-badges"))
            card.selectFirst(".js-like-count")?.text()?.let(PageText::number)?.let {
                items.setNumbers(id, mapOf(LIKES to it.toDouble()))
            }
            fields.described(id, info.mapValues { it.value })
            card.select(".tags a.tag").takeIf { it.isNotEmpty() }?.let { fields.tags(id, it) }
            card.selectFirst(".fanfic-description-text")?.let {
                items.setTexts(id, mapOf(ANNOTATION to PageText.of(it)))
            }
            pictured(card)?.let { items.setPictures(id, listOf(it)) }
            id
        }

    // --- A work's page ---

    /**
     * A work's own page: its header ("hat") and the blocks of it, the table of contents. A page without the header — an
     * error page, a changed markup — says nothing of the work, and nothing is written: what it does not show is not
     * known to be gone. Of the header, a block it has not is a thing the work has not. Of the work the site names
     * [site]: its number.
     */
    private fun work(doc: Document, site: String, now: Instant): Long? {
        val title = doc.selectFirst("h1.heading, h1[itemprop=name]")?.text()?.trim()?.ifEmpty { null }
        val hat = doc.selectFirst(".fanfic-hat")
        if (title == null || hat == null) return null
        val blocks =
            hat.select(".description > .mb-10").associate { block ->
                block.selectFirst("strong")?.text()?.trim()?.removeSuffix(":").orEmpty() to
                    block.selectFirst("strong + div")
            }
        val parts = contents(doc)
        val updated = parts.mapNotNull { it.publishedAt }.maxOrNull()
        val id = items.upsert(ItemHead(site, "$BASE/readfic/$site", title, updatedAt = updated), now).id
        fields.badges(id, doc.selectFirst("section.fanfic-badges"))
        cover(hat)?.let { items.setPictures(id, listOf(it)) }
        doc.selectFirst("section.fanfic-badges button span")?.text()?.let(PageText::number)?.let {
            items.setNumbers(id, mapOf(LIKES to it.toDouble()))
        }
        people(id, hat)
        fields.described(id, blocks.filterKeys { it != "Автор" })
        // The block of tags with no tag found in it: its markup changed, not the work's tags gone
        blocks["Метки"]?.let { block ->
            block.select("a.tag").takeIf { it.isNotEmpty() || block.text().isBlank() }?.let { fields.tags(id, it) }
        }
        items.setTexts(
            id,
            mapOf(
                ANNOTATION to blocks["Описание"]?.let(PageText::of),
                NOTES to blocks["Примечания"]?.let(PageText::of),
                DEDICATION to blocks["Посвящение"]?.let(PageText::of),
            ),
        )
        comments.header(doc, site, id)
        marks(doc, id)
        if (parts.isNotEmpty()) items.saveParts(id, parts, whole = true)
        // A work of one part has its text on its own page, without a table of contents
        else
            doc.selectFirst("#content")?.let { content ->
                val text = PageText.of(content, NOT_THE_TEXT)
                if (text.isNotBlank()) items.saveParts(id, listOf(PartData(ONLY_PART, 0, title, text)))
            }
        return id
    }

    /**
     * The people of a work's header by the site's mark of each: the author and the co-authors — who have no itemprop —
     * are the work's authors; the betas and the gammas are not, kept apart, a work of none of them having none.
     */
    private fun people(id: Long, hat: Element) {
        val people =
            hat.select("a.word-break[href^=/authors/]")
                .groupBy(
                    { a -> a.parent()?.parent()?.selectFirst(".ds-badge")?.text()?.trim()?.lowercase() },
                    { a ->
                        AUTHOR_ID.find(a.attr("href"))?.groupValues?.get(1)?.let { FacetValue(it, a.text().trim()) }
                    },
                )
        // The header names every one of them: the co-authors first, the author after — each written whole, the
        // co-authors of none too
        val authors = AUTHORS.flatMap { people[it].orEmpty() }.filterNotNull()
        if (authors.isNotEmpty()) {
            items.setFacet(id, COAUTHOR, COAUTHORS.flatMap { people[it].orEmpty() }.filterNotNull())
            items.setFacet(id, AUTHOR, authors)
        }
        EDITORS.forEach { (mark, facet) -> items.setFacet(id, facet, people[mark].orEmpty().filterNotNull()) }
    }

    /**
     * The parts the work's table of contents names, each with the day it came out, without their texts: every part the
     * work has on the site.
     */
    private fun contents(doc: Document): List<PartData> =
        doc.select("ul.list-of-fanfic-parts li.part").mapIndexedNotNull { i, li ->
            val a = li.selectFirst("a.part-link[href^=/readfic/]") ?: return@mapIndexedNotNull null
            val partId =
                READFIC.matchEntire(a.attr("href").substringBefore('#').substringBefore('?'))
                    ?.groupValues
                    ?.get(2)
                    ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: return@mapIndexedNotNull null
            PartData(
                partId,
                i,
                li.selectFirst(".part-title")?.text()?.trim(),
                null,
                li.selectFirst(".part-info [title]")?.attr("title")?.let { PageText.russianDate(it) },
            )
        }

    /**
     * The user's own marks of the work in the buttons of its header — liked, read, followed: a button pressed is
     * coloured "success". Read only of a page of a user logged in, the one that has the menu of their liked works: to
     * anyone else the page tells nothing of them.
     */
    private fun marks(doc: Document, id: Long) {
        if (doc.selectFirst("a[href=/home/liked_fanfics]") == null) return
        fun pressed(icon: String): Boolean? =
            doc.select(".hat-actions-container button:has(svg.$icon)").firstOrNull()?.let { b ->
                b.classNames().any { it.startsWith("ds-btn-success") }
            }
        pressed("ic_thumbs-up")?.let {
            context.signals.setSignal(id, Books.LIKED.key, Books.YES.key.takeIf { _ -> it })
        }
        pressed("ic_star-empty")?.let {
            context.signals.setSignal(id, Ficbook.SIGNAL_FOLLOWED, Books.YES.key.takeIf { _ -> it })
        }
        // The box "read" of the work, ticked or not
        when {
            doc.selectFirst("button:has(svg.ic_checkbox-checked2)") != null ->
                context.signals.setSignal(id, Books.READ.key, Books.YES.key)
            doc.selectFirst("button:has(svg.ic_checkbox-unchecked2)") != null ->
                context.signals.setSignal(id, Books.READ.key, null)
        }
    }

    // --- A part ---

    /**
     * The text of a part, of a work the site names [site] known — or made known by the part's own page ([known]): the
     * work's number.
     */
    private fun part(doc: Document, site: String, partId: String, now: Instant): Long? {
        val text = doc.selectFirst("#content")?.let { PageText.of(it, NOT_THE_TEXT) }
        val id = if (text.isNullOrBlank()) null else known(doc, site, now)
        if (text.isNullOrBlank() || id == null) return null
        marks(doc, id)
        val area = doc.selectFirst(".title-area")
        items.saveParts(
            id,
            listOf(
                PartData(
                    partId,
                    -1,
                    area?.selectFirst("h2")?.text()?.trim(),
                    text,
                    area?.selectFirst(".part-date [title]")?.attr("title")?.let { PageText.russianDate(it) },
                )
            ),
        )
        return id
    }

    /**
     * The number of the work the site names [site] if it is known — or made known by the page of its part, opened
     * before the work's: its title is the page's heading. No title, no work.
     */
    private fun known(doc: Document, site: String, now: Instant): Long? {
        items.idOf(site)?.let {
            return it
        }
        val title = doc.selectFirst("h1.heading, h1[itemprop=name]")?.text()?.trim()?.ifEmpty { null }
        return title?.let { items.upsert(ItemHead(site, "$BASE/readfic/$site", it), now).id }
    }

    companion object {
        /** A work's address: "/readfic/<id>", "/readfic/<id>/<part>", "/readfic/<id>/comments". */
        private val READFIC = Regex("/readfic/([0-9a-f-]+)/?([^/]*)/?")
        private val TAG_PAGE = Regex("/tags/(\\d+)/?")

        /** A fandom's own page, the list of its works: "/fanfiction/books/rouling_dzhoan___garri_potter". */
        private val FANDOM_PAGE = Regex("/fanfiction/([^/]+/[^/]+)/?")

        /** A page of the catalogue of the fandoms of a group: "/fanfiction/musicals". */
        private val CATALOGUE = Regex("/fanfiction/([^/]+)/?")

        /** An author's list of series: "/authors/3093607/series". */
        private val AUTHOR_SERIES = Regex("/authors/[^/]+/series/?")

        /**
         * The marks of a work's header of its authors, in their order: the author and the co-authors; of a translation,
         * the translator and the co-translators, whom the site marks as its authors (itemprop=author) — the author of
         * the original is a block of its own (2026-11-19).
         */
        private val AUTHORS = listOf("автор", "переводчик")

        /** The marks of a work's header of its co-authors: of a translation, the co-translators. */
        private val COAUTHORS = listOf("соавтор", "сопереводчик")

        /**
         * A profile's list of the works its author co-wrote, beta-read or gamma-read:
         * "/authors/3599222/profile/coauthor", "/authors/2583506/profile/beta", "/authors/167865/profile/gamma" — the
         * facet the author is of each work's.
         */
        private val PROFILE_LIST = Regex("/authors/([^/]+)/profile/(coauthor|beta|gamma)/?")

        /** The pages of an author's profile, each with the menu of the profile at its side ([FicbookProfileMenu]). */
        private const val PROFILE = "/authors/"
        private val PROFILE_FACETS = mapOf("coauthor" to COAUTHOR, "beta" to BETA, "gamma" to GAMMA)

        /** A profile adds this person to each card. It cannot speak for every participant in that role. */
        fun keys(page: CapturedPage): List<String> =
            ProfileKeys(page).run {
                PageContents.read(extra = works) { read(it) }
            }

        fun capture(page: CapturedPage, context: SourceContext): ParsedPage =
            ProfileKeys(page).run {
                PageContents.capture(context, extra = works, parse = ::read)
            }

        private class ProfileKeys(private val page: CapturedPage) {
            private val path = URI(page.url).path
            private val owner = WRITTEN.matchEntire(path)?.groupValues?.get(1)
            val works = mutableListOf<String>()

            fun read(context: SourceContext): List<Long> =
                FicbookPages(context) { work ->
                        if (owner != null) works.add(PageContents.key(AUTHOR, work, owner))
                    }
                    .read(page)
        }

        private val WRITTEN = Regex("/authors/([^/]+)/profile/works/?")

        /** The marks of a work's header of the people who read it before its readers, not its authors: their facets. */
        private val EDITORS = mapOf("бета" to BETA, "гамма" to GAMMA)

        /** The site's search of tags ([Ficbook.tagSearch]). */
        private const val TAG_SEARCH = "/tags/search"

        /**
         * What the site puts into the text of a part that is not the text: the promotion of another work, put by its
         * scripts into a placeholder among the paragraphs; and the scripts and styles.
         */
        private const val NOT_THE_TEXT = ".js-fanfic-text-promo-placeholder, [class*=promo], script, style"

        /** The id of the work a link leads to: "/readfic/7194723", "/readfic/019b5f41-…". */
        internal fun workId(href: String): String? =
            READFIC.matchEntire(href.substringBefore('?').substringBefore('#'))?.groupValues?.get(1)
    }
}
