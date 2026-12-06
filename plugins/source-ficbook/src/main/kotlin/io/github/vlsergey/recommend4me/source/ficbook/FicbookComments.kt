package io.github.vlsergey.recommend4me.source.ficbook

import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.COMMENTS
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.COMMENTS_CLOSED
import org.jsoup.nodes.Document

/** The comments of a work: what its header tells of them, and the comments its pages show. */
internal class FicbookComments(private val items: ItemStore) {
    /**
     * The comments of a work's header: how many it has, and whether its author closed them — the link to them 0, the
     * button of them disabled ("Автор отключил возможность просматривать и оставлять отзывы") 1, telling their count
     * still; a header of neither says nothing of them.
     */
    fun header(doc: Document, site: String, id: Long) {
        val open = doc.select("a[href=/readfic/$site/comments#comments-list]")
        val closed = doc.select(".hat-actions-container span.disabled:has(svg.ic_bubble-dark-disabled)")
        val closedOf =
            when {
                closed.isNotEmpty() -> 1.0
                open.isNotEmpty() -> 0.0
                else -> null
            }
        val count = (open + closed).firstNotNullOfOrNull { PageText.number(it.text()) }
        items.setNumbers(
            id,
            listOfNotNull(count?.let { COMMENTS to it.toDouble() }, closedOf?.let { COMMENTS_CLOSED to it }).toMap(),
        )
    }

    /**
     * The comments the page shows, on the work's own page of comments or under a part; quotes of other comments left
     * out.
     */
    fun read(doc: Document, id: Long): Boolean {
        val list = doc.select("article.comment-container[id^=com]")
        if (list.isEmpty()) return false
        items.saveReviews(
            id,
            list.mapNotNull { c ->
                val message = c.selectFirst(".js-comment-message") ?: return@mapNotNull null
                val text =
                    PageText.of(message, ".quoted, script, style").ifBlank {
                        return@mapNotNull null
                    }
                ReviewData(
                    c.id().removePrefix("com"),
                    c.selectFirst(".js-comment-author")?.text()?.trim(),
                    null,
                    text,
                    c.selectFirst("time.comment-date")?.let {
                        PageText.russianDate(it.attr("datetime").ifBlank { it.text() })
                    },
                )
            },
        )
        return true
    }
}
