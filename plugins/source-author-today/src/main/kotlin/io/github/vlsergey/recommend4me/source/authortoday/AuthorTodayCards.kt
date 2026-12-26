package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.ANNOTATION
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.AUTHOR
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.BASE
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.CHARS
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.NOTES
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.SERIES
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.STATUS
import java.time.Instant
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** The mobile work and the compact shelves of the library and search. A shelf can belong to another user. */
internal class AuthorTodayCards(private val items: ItemStore) {
    /** A null leaves the ordinary pages to their parser. Stay within the main block of a recognised page. */
    fun read(doc: Document, path: String, page: CapturedPage): List<Long>? {
        val work = WORK.matchEntire(path)?.groupValues?.get(1)
        val library = LIBRARY.matches(path)
        if (work != null && doc.selectFirst(".work-details") != null) return listOfNotNull(mobile(doc, work, page))
        // Validate the links of every card before writing any of them.
        val books =
            when {
                library && doc.selectFirst(PHONE) != null -> doc.select("$PHONE > .workcard").mapNotNull(::phone)
                (library || path == "/search") && doc.selectFirst(SHELF) != null ->
                    doc.select("$SHELF > .bookcard").mapNotNull(::desktop)
                else -> null
            }
        return books
            ?.distinctBy { it.site }
            ?.map { book ->
                save(page, book.site, book.title) { id ->
                    book.block?.let { authors(id, it, ".bookcard-authors") }
                }
            }
    }

    private class Book(val site: String, val title: String, val block: WorkBlock? = null)

    /** The cover and the title link to the same work. A library card also names the work in its own id. */
    private fun desktop(card: Element): Book? {
        val link = card.select(".bookcard-title a[href]").singleOrNull()
        val href = link?.attr("href").orEmpty()
        val site = WORK.matchEntire(href)?.groupValues?.get(1)
        val title = link?.text().orEmpty()
        val cover = card.select("a.book-cover-content, a.book-cover-content-overlay").singleOrNull()
        if (site == null || title.isBlank()) return null
        if (cover?.attr("href") != href || (card.id().isNotEmpty() && card.id() != "work-$site")) {
            throw PageNotReady("The book links on a shelf disagree")
        }
        return Book(site, title, WorkBlock(card))
    }

    /** On the phone the library has no links. Require the same number on the card and in its book data. */
    private fun phone(card: Element): Book? {
        val site = card.attr("data-work-id")
        val data = card.attr("data-work")
        val title = card.select(".workcard-title").singleOrNull()?.text().orEmpty()
        if (title.isBlank() || !data.endsWith(",\"format\":\"EBook\"}")) return null
        if (!NUMBER.matches(site) || !data.startsWith("{\"id\":$site,")) {
            throw PageNotReady("The two book numbers on a mobile shelf disagree")
        }
        return Book(site, title)
    }

    /** Neither the cover carousel nor a link to another book can stand for this book. */
    private fun mobile(doc: Document, site: String, page: CapturedPage): Long? {
        val body = doc.select(".work-details").singleOrNull()
        val header = body?.select(".work-details-header")?.singleOrNull()
        val title = header?.select("h1.card-title")?.singleOrNull()?.text().orEmpty()
        if (body == null || header == null || title.isBlank()) return null
        if (!matches(body, site, title)) throw PageNotReady("The mobile book does not match its address or title")
        // A date of completion labelled by the site as the audiobook's is no date of the book.
        val updated =
            header
                .selectFirst("[data-hint^='Последнее обновление'][data-time]")
                ?.attr("data-time")
                ?.let(AuthorTodayPages::instant)
        return save(page, site, title, updated) { id ->
            fields(body, header, id)
            description(body, id)
            chapters(body, site, id)
        }
    }

    private fun matches(body: Element, site: String, title: String): Boolean {
        val pageTitle = body.ownerDocument()?.select("head > title, body > title")?.singleOrNull()?.text().orEmpty()
        if (title !in pageTitle) return false
        val read = body.select("a.btn-read-work").singleOrNull()?.attr("href")
        val params = body.select("mobile-library-button").singleOrNull()?.attr("params").orEmpty()
        return read == "/reader/$site" && params.startsWith("{workId: $site,") && "format: 'EBook'" in params
    }

    /** Keep evidence of a card even when rereading an old page must leave the known work untouched. */
    private fun save(
        page: CapturedPage,
        site: String,
        title: String,
        updated: Instant? = null,
        fields: AuthorTodayCards.(Long) -> Unit,
    ): Long {
        PageContents.note(items, PageContents.key("card", site))
        val known = if (page.rereading) items.idOf(site) else null
        val head = ItemHead(site, "$BASE/work/$site", title, updatedAt = updated)
        if (known == null) return items.upsert(head, page.capturedAt).id.also { fields(it) }
        // Count every fact on a known book too. A later short shelf entry cannot replace a whole mobile page.
        PageContents.read { target ->
                val id = target.items.upsert(head, page.capturedAt).id
                AuthorTodayCards(target.items).fields(id)
            }
            .forEach { PageContents.note(items, it) }
        return known
    }

    private fun authors(id: Long, block: WorkBlock, selector: String) {
        block.authors("$selector a[href^=/u/]").takeIf { it.isNotEmpty() }?.let { items.setFacet(id, AUTHOR, it) }
    }

    private fun fields(body: Element, header: Element, id: Long) {
        val block = WorkBlock(header)
        authors(id, block, ".card-author")
        block.status()?.let { items.setFacet(id, STATUS, listOf(it)) }
        block.size()?.let { items.setNumbers(id, mapOf(CHARS to it)) }
        block.series()?.let { items.setFacet(id, SERIES, listOf(it)) }
        val (form, genres) = AuthorTodayGenres.genresIn(header.select(".work-stats a[href^=/work/genre/]"))
        val tags =
            body
                .select(".work-tags a[href^=/work/tag/] .tag-text")
                .map { it.text() }
                .filter { it.isNotBlank() }
                .map(AuthorTodayGenres::siteTag)
        AuthorTodayGenres(items).write(id, form, genres, tags.takeIf { it.isNotEmpty() })
        header
            .selectFirst(".work-cover img.cover-image")
            ?.attr("src")
            ?.takeIf { "/content/" in it }
            ?.let { items.setPictures(id, listOf(it.substringBefore('?'))) }
    }

    private fun description(body: Element, id: Long) {
        val blocks = body.select(".card-description").singleOrNull() ?: return
        val texts = buildMap {
            blocks.select(".rich-text-content").singleOrNull()?.let { put(ANNOTATION, PageText.of(it)) }
            blocks.select(".author-notes").singleOrNull()?.let {
                put(NOTES, PageText.of(it, "p.text-primary, script, style"))
            }
        }
            .filterValues { it.isNotBlank() }
        if (texts.isNotEmpty()) items.setTexts(id, texts)
    }

    /** Locked chapters have no address. Missing addresses never cause a previously known chapter to be taken off. */
    private fun chapters(body: Element, site: String, id: Long) {
        val rows = body.select(".work-table-of-content").singleOrNull()?.select("li") ?: return
        val parts = rows.mapIndexedNotNull { position, row ->
            val link = row.select("a[href^=/reader/]").singleOrNull() ?: return@mapIndexedNotNull null
            val path = link.attr("href").substringBefore('?')
            val part = path.removePrefix("/reader/$site/")
            if (!NUMBER.matches(part) || link.text().isBlank()) return@mapIndexedNotNull null
            val stamp = row.selectFirst(".chapter-publish-time [data-time]")?.attr("data-time")
            val date = stamp?.let(AuthorTodayPages::instant)
            PartData(part, position, link.text(), null, date)
        }
        if (parts.isNotEmpty()) items.saveParts(id, parts, whole = parts.size == rows.size)
    }

    private companion object {
        const val SHELF = "#search-results .book-shelf"
        const val PHONE = ".page-content.profile.library .works.shelf"
        private val NUMBER = Regex("[1-9]\\d*")
        private val WORK = Regex("/work/([1-9]\\d*)/?")
        private val LIBRARY = Regex("/u/[^/]+/library(?:/[^/]+)?/?")
    }
}
