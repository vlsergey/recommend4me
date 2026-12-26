package io.github.vlsergey.recommend4me.source.f95zone

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * The header of a thread page, as the page shows it: the title with its prefixes, the tags, the thread's own rating and
 * the tab of its reviews. The elements are kept for the compact copy of the page ([ThreadPageParser]).
 *
 * The rating is the reviews' since the site's reviews of 2026-11 ("f95rv"): the banner of the header shows their
 * average — a ring to a member, stars to a guest — and how many there are; a copy kept before shows the rating widget
 * of then, its average and its votes.
 */
internal class ThreadHeader(doc: Document) {

    val titleElement: Element? = doc.selectFirst("h1.p-title-value")

    val tagElements: List<Element> = doc.select(".js-tagList a.tagItem")

    // The thread's own rating stands in the header's page action; the sidebar's lists of
    // other threads carry rating rows too, and the first of them is not this thread's
    private val outdated =
        doc.child(0).attributesSize() == 0 && doc.body().attr("data-compact") != ThreadPageParser.COMPACT_VERSION
    private val fresh = !doc.body().hasAttr("data-compact")

    val pageAction: Element? = if (outdated) null else doc.selectFirst(".p-title-pageAction")

    // "/threads/<slug>.<id>/reviews/"; "br-reviews/" of a copy kept before
    val reviewsTab: Element? = doc.select("a.tabs-tab").firstOrNull { REVIEWS_TAB.containsMatchIn(it.attr("href")) }

    private val prefixes =
        doc.select("h1.p-title-value a.labelLink").mapNotNull { a ->
            val id = Regex("prefix_id=(\\d+)").find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
            id?.let { it to a.text().trim() }
        }

    private val tags = tagElements.map { it.text().trim() }.filter { it.isNotEmpty() }

    // Logged in: a rating widget whose average and vote count sit in its attributes
    private val widget = pageAction?.selectFirst("select[data-initial-rating]")
    private val ratingRow = pageAction?.selectFirst(".ratingStarsRow")

    // The reviews' banner: a member's ring of the average, a guest's stars; and their count
    private val banner = pageAction?.selectFirst(".f95rv-banner")
    private val bannerCount =
        banner?.selectFirst(".f95rv-banner-count")?.text()?.let {
            COUNT.find(it)?.value?.replace(",", "")?.toIntOrNull()
        }

    private val ratingAverage =
        widget?.attr("data-initial-rating")?.toDoubleOrNull()
            ?: ratingRow?.selectFirst(".bratr-rating")?.attr("title")?.let(::number)
            ?: banner?.selectFirst(".f95rv-banner-ringValue")?.text()?.let(::number)
            ?: banner?.selectFirst(".f95rv-stars[aria-label]")?.attr("aria-label")?.let(::number)

    private val ratingCount =
        (widget?.attr("data-vote-content") ?: ratingRow?.selectFirst(".ratingStarsRow-text")?.text())?.let {
            VOTES.find(it)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
        } ?: bannerCount

    // A tab without a number in brackets is a tab of a game nobody has reviewed yet
    private val reviewCount =
        reviewsTab?.let { tab ->
            IN_BRACKETS.find(tab.text())?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0
        } ?: bannerCount

    private val title = titleElement?.let { h1 ->
        val text = h1.clone().also { it.select("a.labelLink, span.label, span.label-append").remove() }.text().trim()
        val name = text.substringBefore('[').trim()
        val version = Regex("\\[([^\\]]+)]").find(text)?.groupValues?.get(1)?.trim()
        name.takeIf { it.isNotEmpty() }?.let { ThreadTitle(it, version) }
    }

    /**
     * The page: this header with what the first [post] says, kept as [compactHtml]; with no first post, a page that
     * says nothing of the game.
     */
    fun page(post: FirstPost?, compactHtml: String): ThreadPage =
        ThreadPage(
            prefixes = prefixes,
            tags = tags,
            overview = post?.overview,
            overviewSpoilers = post?.overviewSpoilers,
            genre = post?.genre,
            changelog = post?.changelog,
            changelogLatest = post?.changelogLatest,
            developerNotes = post?.developerNotes,
            attributes = post?.attributes ?: emptyMap(),
            ratingAverage = ratingAverage,
            ratingCount = ratingCount,
            reviewCount = reviewCount,
            spoilersHidden = post?.spoilersHidden ?: false,
            headerOutdated = outdated,
            fresh = fresh,
            compactHtml = compactHtml,
            title = title,
            hasFirstPost = post != null,
        )

    private companion object {
        val NUMBER = Regex("[0-9]+(\\.[0-9]+)?")
        private val COUNT = Regex("[0-9][0-9,]*")
        private val REVIEWS_TAB = Regex("/(br-)?reviews/")
        private val VOTES = Regex("([0-9][0-9,]*)\\s*Votes?")
        private val IN_BRACKETS = Regex("\\(([0-9][0-9,]*)\\)")

        fun number(text: String): Double? = NUMBER.find(text)?.value?.toDoubleOrNull()
    }
}
