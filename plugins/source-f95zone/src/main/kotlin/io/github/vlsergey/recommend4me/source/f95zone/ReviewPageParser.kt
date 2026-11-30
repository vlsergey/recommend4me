package io.github.vlsergey.recommend4me.source.f95zone

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

data class Review(
    val reviewId: Long,
    val author: String?,
    /** The reviewer's own rating, 1..5. */
    val stars: Double?,
    val content: String,
    val postedAt: OffsetDateTime?,
)

/** One page of a thread's reviews (twenty, newest first) and how many pages there are. */
data class ReviewPage(val reviews: List<Review>, val lastPage: Int)

/**
 * Parses a page of the reviews of a thread: of the site's reviews of 2026-11 ("f95rv"), every version's newest first
 * (`/threads/<id>/reviews/page-<n>?sort=newest`), a review a card; of a page kept before, the "Reviews" tab of then
 * (`/br-reviews/page-<n>`). The highlights above the list — the most helpful, quoted — are no cards.
 */
object ReviewPageParser {

    private val NUMBER = Regex("[0-9]+(\\.[0-9]+)?")
    private val REVIEW_ID = Regex("review-(\\d+)")

    // "2026-09-20T02:04:24+0300": the offset without a colon
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxx")

    fun parse(html: String): ReviewPage {
        val doc = Jsoup.parse(html, "https://f95zone.to/")
        val reviews = doc.select("article.f95rv-card, .message--review").mapNotNull { review(it) }
        val lastPage = doc.select(".pageNav-main a").mapNotNull { it.text().trim().toIntOrNull() }.maxOrNull() ?: 1
        return ReviewPage(reviews, lastPage)
    }

    private fun review(el: Element): Review? {
        val id = REVIEW_ID.find(el.attr("data-content"))?.groupValues?.get(1)?.toLongOrNull() ?: return null
        return contentOf(el)?.let { content ->
            Review(
                reviewId = id,
                author = el.attr("data-author").ifBlank { null },
                stars =
                    (el.selectFirst(".f95rv-card-rating")?.text() ?: el.selectFirst(".bratr-rating")?.attr("title"))
                        ?.let { NUMBER.find(it)?.value?.toDoubleOrNull() },
                content = content,
                postedAt =
                    el.selectFirst("time[datetime]")?.attr("datetime")?.let {
                        runCatching { OffsetDateTime.parse(it, TIME) }.getOrNull()
                    },
            )
        }
    }

    /** The reviewer's own words; null of a review with none. */
    private fun contentOf(el: Element): String? =
        (el.selectFirst(".f95rv-card-body") ?: el.selectFirst(".message-body .bbWrapper"))?.let(::text)?.ifBlank {
            null
        }

    /** The text with its line breaks; quotes of other posts left out — they are someone else's words. */
    private fun text(body: Element): String {
        body.select("blockquote, .bbCodeBlock--quote, script, style").remove()
        val out = StringBuilder()
        fun walk(node: org.jsoup.nodes.Node) {
            when (node) {
                is TextNode -> out.append(node.wholeText)
                is Element -> {
                    if (node.tagName() == "br") out.append('\n')
                    val block = node.tagName() in setOf("div", "p", "li", "ul", "ol")
                    if (block) out.append('\n')
                    node.childNodes().forEach(::walk)
                    if (block) out.append('\n')
                }
            }
        }
        body.childNodes().forEach(::walk)
        return out.toString().lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
