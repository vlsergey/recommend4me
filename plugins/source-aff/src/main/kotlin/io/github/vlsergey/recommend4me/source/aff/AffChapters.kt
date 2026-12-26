package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.PartData
import org.jsoup.nodes.Document

/** A current page gives the whole menu and the text of one chapter. A saved reader page can fill a gap. */
internal class AffChapters(private val items: ItemStore) {
    fun read(doc: Document, site: String, id: Long) {
        val named =
            doc.select("select.chapter-select option[value]").map { o ->
                val number = o.attr("value").trim()
                PartData(number, (number.toIntOrNull() ?: 0) - 1, chapterTitle(o.text()), null)
            }
        val shown = shown(doc)
        val parts = named.filter { it.id != shown?.id } + listOfNotNull(shown)
        if (parts.isNotEmpty()) items.saveParts(id, parts, whole = named.isNotEmpty())
        if (shown != null) note(site, shown)
    }

    /** Never replace newer text or change the current table of contents on the strength of a saved menu. */
    fun recover(doc: Document, site: String?, id: Long?): List<Long> {
        val shown = shown(doc) ?: return emptyList()
        if (site == null || id == null) throw PageNotReady("AFF chapter awaiting a known work and its card")
        when (items.parts(id)[shown.id]) {
            null -> items.saveParts(id, listOf(shown), whole = false)
            false -> {
                // A chapter taken off the site has a stored part but is absent from the current table of contents.
                if (items.contents(id).any { it.id == shown.id })
                    items.saveParts(id, listOf(shown.copy(position = -1, title = null)), whole = false)
            }
            true -> Unit
        }
        note(site, shown)
        return listOf(id)
    }

    private fun note(site: String, shown: PartData) =
        PageContents.note(items, PageContents.key("reader", site, shown.id))

    private fun shown(doc: Document): PartData? {
        val number = doc.selectFirst("select.chapter-select option[selected]")?.attr("value")?.trim() ?: Aff.FIRST_PART
        val text =
            doc.selectFirst("div.chapter-content-card div.chapter-body")?.let { PageText.of(it) }?.ifBlank { null }
        return text?.let {
            PartData(
                number,
                (number.toIntOrNull() ?: 1) - 1,
                doc.selectFirst("div.chapter-content-card h2.chapter-title")?.text()?.trim()?.ifEmpty { null },
                it,
            )
        }
    }

    /** "Chapter 1 - Unimportant" → "Unimportant"; "Chapter 2" stays. */
    private fun chapterTitle(text: String): String =
        text.trim().let { t -> Regex("^Chapter \\d+\\s*-\\s*(.+)$").find(t)?.groupValues?.get(1) ?: t }
}
