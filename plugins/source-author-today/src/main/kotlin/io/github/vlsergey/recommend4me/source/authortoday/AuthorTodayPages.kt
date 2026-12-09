package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.ADULT
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.ANNOTATION
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.AUTHOR
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.AWARDS
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.BASE
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.CHARS
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.COMMENTS
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.COMMENTS_CLOSED
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.LIKES
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.NOTES
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.REVIEWS
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.SERIES
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.STATUS
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.VIEWS
import java.net.URI
import java.time.Instant
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Reads the pages of author.today and writes what they say. Every page with cards of works — a genre, a search, a
 * library, a series, an author's works — gives those works as the cards show them; a work's page gives the rest of the
 * work; a page of reviews its reviews ([AuthorTodayReviews]); the reader the text of a chapter ([AuthorTodayReader]); a
 * work downloaded whole the texts of its chapters ([AuthorTodayDownload]). A page the parser does not know gives the
 * cards it has, if any.
 */
class AuthorTodayPages(context: SourceContext) {

    private val items = context.items
    private val genres = AuthorTodayGenres(items)
    private val marks = AuthorTodayMarks(context)
    private val reviews = AuthorTodayReviews(items)
    private val reader = AuthorTodayReader(items)
    private val download = AuthorTodayDownload(items)
    private val series = AuthorTodaySeries(items)
    private val access = AuthorTodayAccess(items)
    private val menu = AuthorTodayProfileMenu(context)

    /** The works the page wrote, by their numbers. */
    fun read(page: CapturedPage): List<Long> {
        val doc = Jsoup.parse(page.html, page.url)
        val path = runCatching { URI(page.url).path }.getOrDefault("")
        // The user's own marks are shown only to a user who is logged in: a guest's page says nothing of them. A page
        // comes with no scripts (PageSecrets), so the user is told by the header's link to their own page, of the
        // desktop's markup and the mobile's alike (2026-12-05: the scripts' "isAuthenticated" came no more since
        // 2026-10-22, and no mark of the user was read)
        val loggedIn = doc.selectFirst(LOGGED_IN) != null
        val touched = LinkedHashSet<Long>()
        touched += cards(doc, page.capturedAt, loggedIn)
        // A series' own page, and an author's list of series: after the cards, whose works they list
        AuthorTodaySeries.SERIES.matchEntire(path)?.groupValues?.get(1)?.let { series.page(doc, it) }
        if (AUTHOR_SERIES.matches(path)) series.list(doc)
        if (path.startsWith(PROFILE)) menu.read(doc)
        WORK.matchEntire(path)?.let { m -> workPage(doc, page, m, loggedIn)?.let { touched += it } }
        REVIEW.matchEntire(path)?.let { m -> reviews.review(doc, m.groupValues[1])?.let { touched += it } }
        if (path == AuthorTodayDownload.PATH) download.page(page)?.let { touched += it }
        READER.matchEntire(path)?.let { m ->
            // "Read" opens the reader at the work alone, "/reader/676118": the chapter it shows is the page's
            // canonical address
            val chapter = m.groups[2]?.value ?: canonicalChapter(doc, m.groupValues[1])
            if (chapter != null) reader.chapter(doc, m.groupValues[1], chapter, page.capturedAt)?.let { touched += it }
        }
        return touched.toList()
    }

    /**
     * A work's own page [m] — the work's, or its list of reviews, of a work known — written: the work's number; none of
     * a page that told nothing.
     */
    private fun workPage(doc: Document, page: CapturedPage, m: MatchResult, loggedIn: Boolean): Long? {
        val site = m.groupValues[1]
        return when (m.groupValues[2]) {
            "" -> work(doc, page.html, site, page.capturedAt, loggedIn)
            "/reviews" -> items.idOf(site)?.takeIf { reviews.list(doc, it) }
            else -> null
        }
    }

    /** The chapter of [workId] the reader's page names as its canonical address. */
    private fun canonicalChapter(doc: Document, workId: String): String? {
        val href = doc.selectFirst("link[rel=canonical]")?.attr("href")
        val m = href?.let { runCatching { URI(it).path }.getOrNull() }?.let(READER::matchEntire)
        return m?.groups?.get(2)?.value?.takeIf { m.groupValues[1] == workId }
    }

    // --- Cards of a list ---

    /** Every card of a work on the page. */
    private fun cards(doc: Document, now: Instant, loggedIn: Boolean): List<Long> =
        doc.select(".book-row").mapNotNull { card ->
            cardHead(card, now)?.also { id -> cardFields(card, id, loggedIn) }
        }

    /** The work a card is of, written with its title and day: its number; none of a card that names no work. */
    private fun cardHead(card: Element, now: Instant): Long? {
        val link = card.selectFirst(".book-title a[href^=/work/]")
        val site = link?.let { WORK_ID.find(it.attr("href"))?.groupValues?.get(1) }
        val title = link?.text()?.trim()?.ifEmpty { null }
        if (site == null || title == null) return null
        return items.upsert(ItemHead(site, "$BASE/work/$site", title, updatedAt = WorkBlock(card).updatedAt()), now).id
    }

    /**
     * What a card tells of its work [id] besides its head: the fields, the numbers, the annotation, the cover — and, to
     * the user [loggedIn], the shelf of the library.
     */
    private fun cardFields(card: Element, id: Long, loggedIn: Boolean) {
        val block = WorkBlock(card)
        block.authors(".book-author a[href^=/u/]").takeIf { it.isNotEmpty() }?.let { items.setFacet(id, AUTHOR, it) }
        AuthorTodayGenres.genresIn(card.select(".book-genres a[href^=/work/genre/]")).let { (form, genres) ->
            this.genres.write(id, form, genres, tags = null)
        }
        block.status()?.let { items.setFacet(id, STATUS, listOf(it)) }
        block.series()?.let { items.setFacet(id, SERIES, listOf(it)) }
        adult(id, card.selectFirst(".label-adult-only") != null)
        items.setNumbers(
            id,
            listOfNotNull(
                    block.size()?.let { CHARS to it },
                    block.stat("Просмотры")?.let { VIEWS to it },
                    block.stat("Понравилось")?.let { LIKES to it },
                    block.stat("Комментарии")?.let { COMMENTS to it },
                    block.stat("Рецензии")?.let { REVIEWS to it },
                )
                .toMap(),
        )
        card.selectFirst(".annotation")?.let { items.setTexts(id, mapOf(ANNOTATION to PageText.of(it))) }
        cover(card.selectFirst("img"))?.let { items.setPictures(id, listOf(it)) }
        access.card(id, card, loggedIn)
        if (loggedIn) marks.library(id, card.selectFirst("library-button"))
    }

    /**
     * The site's "18+" of the work, a flag kept as the site gives it (owner, 2026-12-06): the age ratings it lets the
     * work have are the plugin's word of it ([AuthorToday.schema]).
     */
    private fun adult(id: Long, adult: Boolean) {
        val flag = if (adult) Books.YES else Books.NO
        items.setFacet(id, ADULT, listOf(FacetValue(flag.key, flag.modelName)))
    }

    // --- A work's page ---

    /** A work's page, of the work the site names [site]: its number; none of a page without its panel. */
    private fun work(doc: Document, html: String, site: String, now: Instant, loggedIn: Boolean): Long? {
        val panel = doc.selectFirst(".book-meta-panel")
        val title = panel?.selectFirst(".book-title")?.text()?.trim()?.ifEmpty { null }
        if (panel == null || title == null) return null
        val block = WorkBlock(panel)
        val id = items.upsert(ItemHead(site, "$BASE/work/$site", title, updatedAt = block.updatedAt()), now).id
        block.authors(".book-authors a[href^=/u/]").takeIf { it.isNotEmpty() }?.let { items.setFacet(id, AUTHOR, it) }
        val (form, genres) = AuthorTodayGenres.genresIn(panel.select(".book-genres a[href^=/work/genre/]"))
        // The tags of the block of them; no block — a changed markup — is no word that the work has none
        val tags =
            panel.selectFirst(".tags")?.let { block ->
                block.select("a").map { a -> AuthorTodayGenres.siteTag(a.attr("title").ifBlank { a.text() }.trim()) }
            }
        this.genres.write(id, form, genres, tags)
        block.status()?.let { items.setFacet(id, STATUS, listOf(it)) }
        block.series()?.let {
            items.setFacet(id, SERIES, listOf(it))
            series.place(id, panel)
        }
        // The work's "18+" told by its panel; a panel without it says nothing — the card says so
        if (panel.selectFirst(".label-adult-only") != null) adult(id, true)
        val like = LIKE_BUTTON.find(html)
        workNumbers(doc, block, panel, id, like)
        workTexts(doc, id)
        chapters(doc, id)
        (cover(doc.selectFirst(".book-cover img.cover-image"))
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { "/content/" in it })
            ?.let { items.setPictures(id, listOf(it)) }
        access.page(id, doc.selectFirst("buy-button, mobile-buy-button"), loggedIn)
        if (loggedIn) marks.ofWork(id, doc, html, like)
        return id
    }

    /**
     * The numbers of the work its page shows: its size and views on its [panel], the likes of its like button ([like])
     * or of the panel, the comments, the reviews and the awards; whether its comments are closed ([commentsClosed]).
     */
    private fun workNumbers(doc: Document, block: WorkBlock, panel: Element, id: Long, like: MatchResult?) {
        items.setNumbers(
            id,
            listOfNotNull(
                    block.size()?.let { CHARS to it },
                    block.stat("Просмотры")?.let { VIEWS to it },
                    (like?.groupValues?.get(1)?.toDoubleOrNull()
                            ?: panel.selectFirst(".like-count")?.text()?.let(PageText::number)?.toDouble())
                        ?.let { LIKES to it },
                    doc.selectFirst("#commentTotalCount")
                        ?.text()
                        ?.let(PageText::number)
                        ?.takeIf { it > 0 }
                        ?.let { COMMENTS to it.toDouble() },
                    doc.select("a[href=/work/$id/reviews]")
                        .firstNotNullOfOrNull { PageText.number(it.text()) }
                        ?.let { REVIEWS to it.toDouble() },
                    panel.selectFirst(".btn-reward")?.text()?.let(PageText::number)?.let { AWARDS to it.toDouble() },
                    commentsClosed(doc)?.let { COMMENTS_CLOSED to it },
                )
                .toMap(),
        )
    }

    /** The annotation and the author's notes of the work's tab of texts. */
    private fun workTexts(doc: Document, id: Long) {
        // The texts of the tab of them; no tab — a changed markup — is no word that the work has none
        if (doc.selectFirst("#tab-annotation") == null) return
        val annotation = doc.select("#tab-annotation .annotation .rich-content")
        val notes = annotation.firstOrNull {
            it.selectFirst("p.text-primary")?.text()?.startsWith("Примечания") == true
        }
        items.setTexts(
            id,
            mapOf(
                ANNOTATION to annotation.firstOrNull { it != notes }?.let(PageText::of),
                NOTES to notes?.let { n -> PageText.of(n, "p.text-primary, script, style") },
            ),
        )
    }

    /**
     * The chapters the work's table of contents names, each with the day it came out, without their texts: every
     * chapter the work has on the site — one it no longer names is taken off it.
     */
    private fun chapters(doc: Document, id: Long) {
        val parts =
            doc.select("#tab-chapters .table-of-content li").mapIndexedNotNull { i, li ->
                val a = li.selectFirst("a[href^=/reader/]") ?: return@mapIndexedNotNull null
                val partId =
                    READER.matchEntire(a.attr("href").substringBefore('?'))?.groups?.get(2)?.value
                        ?: return@mapIndexedNotNull null
                PartData(
                    partId,
                    i,
                    a.text().trim(),
                    null,
                    li.selectFirst("[data-time]")?.attr("data-time")?.let(::instant),
                )
            }
        if (parts.isNotEmpty()) items.saveParts(id, parts, whole = true)
    }

    companion object {
        private val WORK = Regex("/work/(\\d+)(/reviews)?/?")

        /** An author's list of series: "/u/denratmanov/series". */
        private val AUTHOR_SERIES = Regex("/u/[^/]+/series/?")

        /** The pages of an author, each with the menu of the author's page over it ([AuthorTodayProfileMenu]). */
        private const val PROFILE = "/u/"
        private val REVIEW = Regex("/review/(\\d+)/?")
        private val READER = Regex("/reader/(\\d+)(?:/(\\d+))?/?")
        private val WORK_ID = Regex("^/work/(\\d+)")

        /** The link to the user's own page, which the site's header has for the user logged in alone. */
        private const val LOGGED_IN = "a[href=/account/my-page]"
        private val LIKE_BUTTON =
            Regex(
                "name: 'like-button', params: \\{targetId: \\d+, likeCount: (\\d+), type: 'Work', " +
                    "disabled: \\w+, voteId: ([^}\\s]+)\\s*}"
            )

        /** The site's line of a work whose author lets only their friends comment on it, of either gender. */
        private val FRIENDS_ONLY = Regex("^.+ разрешила? комментировать это произведение только своим друзьям\\.$")

        /**
         * Whether the work's comments are closed to the public: 1 — the block of comments says its author lets only
         * their friends comment on it; 0 — it has the form of a comment; nothing — the block is not loaded yet (the
         * site loads it after the page) or says neither, a guest's "only the registered may comment" among them.
         */
        private fun commentsClosed(doc: Document): Double? {
            val block = doc.selectFirst("#commentsAsync") ?: return null
            return when {
                block.select(".tag-box p").any { FRIENDS_ONLY.matches(it.text().trim()) } -> 1.0
                block.selectFirst("comment-form-v1") != null -> 0.0
                else -> null
            }
        }

        internal fun instant(value: String): Instant? = runCatching {
            Instant.parse(value.let { if (it.endsWith("Z")) it else "${it}Z" })
        }
            .getOrNull()

        private fun cover(img: Element?): String? =
            img?.attr("src")?.takeIf { it.contains("/content/") }?.substringBefore('?')
    }
}
