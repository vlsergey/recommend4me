package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.BASE
import java.time.Instant
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** The reader of the site: the text of a chapter, and the work it is of when the work is not known yet. */
internal class AuthorTodayReader(private val items: ItemStore) {

    /**
     * The text of a chapter of the work the site names [workId] as the reader shows it: the work's number. Nothing
     * while the reader has not loaded it yet.
     */
    fun chapter(doc: Document, workId: String, addressed: String?, snapshot: CapturedPage): Long? {
        val container = doc.select("#text-container").singleOrNull() ?: return null
        val heading = container.select("h1").singleOrNull()?.text()?.trim()
        val page = ReaderChapter(doc, workId)
        val text = PageText.of(container, "h1, script, style")
        val chapter = page.resolve(addressed, heading)
        return when {
            text.isBlank() -> null
            chapter == null -> missing(snapshot, workId, heading, page)
            else ->
                known(page.title, workId, heading, snapshot.capturedAt)?.also { id ->
                    items.saveParts(id, listOf(PartData(chapter, -1, heading, text)))
                    PageContents.note(items, PageContents.key("reader", workId, chapter))
                }
        }
    }

    private fun missing(snapshot: CapturedPage, workId: String, heading: String?, page: ReaderChapter): Long? {
        if (snapshot.rereading && page.switched(heading)) {
            val id = items.idOf(workId)
            val part =
                id?.let(items::contents)
                    ?.singleOrNull { it.title == heading }
                    ?.takeUnless { it.id == page.sharedChapter() }
            if (id != null && part != null && items.parts(id)[part.id] == true) {
                // The current chapter is already kept. Never attach its text to a stale sharing URL.
                PageContents.note(items, PageContents.key("reader", workId, part.id))
                return id
            }
        }
        PageContents.retry(items, "Unconfirmed reader chapter")
        return null
    }

    /**
     * The number of the work if it is known — or made known by the reader's page, opened before the work's: its title
     * is the page's. No title, no work.
     */
    private fun known(pageTitle: String, workId: String, heading: String?, now: Instant): Long? {
        items.idOf(workId)?.let {
            return it
        }
        // The reader before the work's page: the title is the page's, "Книга <title>, <chapter>, <author> читать
        // онлайн"
        val title =
            pageTitle
                .removePrefix("Книга ")
                .substringBefore(", ${heading ?: "\u0000"}")
                .substringBefore(" читать онлайн")
                .trim()
        return if (title.isEmpty()) null else items.upsert(ItemHead(workId, "$BASE/work/$workId", title), now).id
    }
}

/**
 * Opening a book can leave the address at /reader/WORK. On changing chapters the reader can update the visible heading
 * and title while canonical and Open Graph links still belong to the previous chapter. Use navigation metadata as a
 * fallback only. A chapter in the current URL takes precedence over stale links.
 */
private class ReaderChapter(private val doc: Document, private val work: String) {
    // The mobile reader places its title in the body.
    val title = doc.select("head > title, body > title").singleOrNull()?.text().orEmpty()

    fun resolve(addressed: String?, heading: String?): String? {
        val canonical = doc.select("link[rel=canonical]").singleOrNull()?.let { chapter(it.absUrl("href")) }
        val url = doc.select("meta[property=og:url]").singleOrNull()
        val direct = addressed ?: canonical
        if (switched(heading)) {
            return addressed?.takeUnless { it == sharedChapter() }
        }
        val desktop = desktop(url, heading)
        val mobile = mobile(doc.select("select#workChapters").singleOrNull(), heading)
        return listOfNotNull(direct, desktop, mobile).distinct().singleOrNull()
    }

    fun sharedChapter(): String? =
        doc.select("meta[property=og:url]").singleOrNull()?.let { chapter(it.attr("content")) }

    fun switched(heading: String?): Boolean {
        val shared = doc.select("meta[property=og:title]").singleOrNull()?.attr("content")
        return matchesTitle(heading) && !shared.isNullOrBlank() && ", $heading," !in shared
    }

    private fun chapter(url: String): String? {
        val path = url.substringBefore('?').substringBefore('#').removeSuffix("/")
        val prefix = "$BASE/reader/$work/"
        return if (path.startsWith(prefix)) path.removePrefix(prefix).takeIf(NUMBER::matches) else null
    }

    private fun matchesTitle(heading: String?): Boolean =
        !heading.isNullOrBlank() && title.startsWith("Книга ") && ", $heading," in title

    private fun desktop(url: Element?, heading: String?): String? {
        val shared = doc.select("meta[property=og:title]").singleOrNull()?.attr("content")
        if (!matchesTitle(heading) || shared != title) return null
        val rows = doc.select(".reader-aside .contents ul[data-bind*=chapters] > li[data-bind*=currentChapterId]")
        val active = rows.singleOrNull { it.hasClass("active") }
        return if (active != null && active === rows.singleOrNull { it.text() == heading })
            url?.let { chapter(it.attr("content")) }
        else null
    }

    private fun mobile(menu: Element?, heading: String?): String? {
        if (menu == null || !matchesTitle(heading) || "currentChapterId" !in menu.attr("data-bind")) return null
        val link = menu.closest(".main-navbar")?.select("a[href*=/work/]")?.singleOrNull()
        val options = menu.select("option")
        val current = options.singleOrNull { it.text() == heading }
        return current?.attr("value")?.takeIf { value ->
            link?.absUrl("href") == "$BASE/work/$work" &&
                NUMBER.matches(value) &&
                options.count { it.attr("value") == value } == 1 &&
                options.none { it.hasAttr("selected") && it !== current }
        }
    }

    private companion object {
        private val NUMBER = Regex("[1-9]\\d*")
    }
}
