package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.PartData
import java.net.URI
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/**
 * A WORK DOWNLOADED WHOLE (owner, 2026-12-09: "the plugin must learn to split what was downloaded into its chapters"):
 * author.today gives the user logged in a work as one FictionBook file when its author lets it be downloaded
 * ("/work/download?id=<work>&type=fb2"), its chapters the sections of its body, each with its title and none with the
 * chapter's id. The sections are the chapters of the work's table of contents as kept of its page, one by one in their
 * order: each is that chapter's text, as the reader would show it, when the book has as many sections as the table has
 * chapters and every section's title is its chapter's. A book that differs from the table in either says nothing — its
 * chapters are not guessed.
 */
internal class AuthorTodayDownload(private val items: ItemStore) {

    /**
     * The book a download's [page] gives — its address the download's, "/work/download?id=<work>&type=fb2&…", its
     * content the FictionBook file unpacked —: the work's number; none of another format or of a book not written.
     */
    fun page(page: CapturedPage): Long? {
        val query = runCatching { URI(page.url).rawQuery }.getOrNull().orEmpty()
        val params = query.split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val work = params["id"]?.takeIf { params["type"] == "fb2" } ?: return null
        return book(page.html, work)
    }

    /** The chapters of the work the site names [workId] in the book [xml]: the work's number; none if not written. */
    private fun book(xml: String, workId: String): Long? {
        val id = items.idOf(workId)
        val contents = id?.let(items::contents).orEmpty()
        val sections = sections(xml)
        val same =
            contents.size == sections.size &&
                contents.zip(sections).all { (part, section) -> plain(part.title) == plain(section.first) }
        if (id == null || contents.isEmpty() || !same) {
            if (sections.isNotEmpty()) PageContents.retry(items, "FB2 sections awaiting a matching table of contents")
            return null
        }
        items.saveParts(
            id,
            contents.zip(sections).map { (part, section) ->
                PartData(part.id, part.position, part.title, section.second)
            },
        )
        return id
    }

    /**
     * The sections of the book's body, in their order: the title of each — its lines joined as the table of contents
     * joins them, "Часть I. Глава 1" — and its text, paragraph after paragraph, a poem's every line one.
     */
    private fun sections(xml: String): List<Pair<String, String>> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        // The body of the text is the one of no name: "notes" and "comments" are bodies of their own
        val body = doc.getElementsByTag("body").firstOrNull { !it.hasAttr("name") } ?: return emptyList()
        return body
            .children()
            .filter { it.tagName() == "section" }
            .map { section ->
                val title = section.children().firstOrNull { it.tagName() == "title" }
                val heading = title?.children()?.joinToString(". ") { it.text().trim() }.orEmpty()
                heading to text(section, title)
            }
    }

    /** The text of a [section] as the reader shows a chapter: its paragraphs, its [title] left out. */
    private fun text(section: Element, title: Element?): String {
        val page = Jsoup.parse("<div></div>").selectFirst("div")!!
        section
            .select(PARAGRAPHS)
            .filter { p -> title == null || p.parents().none { it === title } }
            .forEach {
                page.appendElement("p").text(it.text())
            }
        return PageText.of(page)
    }

    /** A title as compared: its spaces one. */
    private fun plain(title: String?) = title.orEmpty().replace(Regex("\\s+"), " ").trim()

    companion object {
        /** The address of a download: of a work, in the format its query names. */
        const val PATH = "/work/download"

        /** The lines of a section's text: its paragraphs, a poem's lines, its subtitles, an epigraph's author. */
        private const val PARAGRAPHS = "p, v, subtitle, text-author"
    }
}
