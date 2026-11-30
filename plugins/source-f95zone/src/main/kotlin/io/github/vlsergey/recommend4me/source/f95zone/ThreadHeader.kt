package io.github.vlsergey.recommend4me.source.f95zone

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * The header of a thread page, as the page shows it: the title with its prefixes, the tags, the thread's own rating and
 * the tab of its reviews. The elements are kept for the compact copy of the page ([ThreadPageParser]).
 */
internal class ThreadHeader(doc: Document) {

    val titleElement: Element? = doc.selectFirst("h1.p-title-value")

    val tagElements: List<Element> = doc.select(".js-tagList a.tagItem")

    // The thread's own rating stands in the header's page action; the sidebar's lists of
    // other threads carry rating rows too, and the first of them is not this thread's
    val outdated =
        doc.child(0).attributesSize() == 0 && doc.body().attr("data-compact") != ThreadPageParser.COMPACT_VERSION

    val pageAction: Element? = if (outdated) null else doc.selectFirst(".p-title-pageAction")

    val reviewsTab: Element? = doc.select("a.tabs-tab").firstOrNull { it.attr("href").contains("br-reviews") }

    private val prefixes =
        doc.select("h1.p-title-value a.labelLink").mapNotNull { a ->
            val id = Regex("prefix_id=(\\d+)").find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
            id?.let { it to a.text().trim() }
        }

    private val tags = tagElements.map { it.text().trim() }.filter { it.isNotEmpty() }

    // Logged in: a rating widget whose average and vote count sit in its attributes
    private val widget = pageAction?.selectFirst("select[data-initial-rating]")
    private val ratingRow = pageAction?.selectFirst(".ratingStarsRow")

    private val ratingAverage =
        widget?.attr("data-initial-rating")?.toDoubleOrNull()
            ?: ratingRow?.selectFirst(".bratr-rating")?.attr("title")?.let { NUMBER.find(it)?.value?.toDoubleOrNull() }

    private val ratingCount =
        (widget?.attr("data-vote-content") ?: ratingRow?.selectFirst(".ratingStarsRow-text")?.text())?.let {
            VOTES.find(it)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
        }

    // A tab without a number in brackets is a tab of a game nobody has reviewed yet
    private val reviewCount = reviewsTab?.let { tab ->
        IN_BRACKETS.find(tab.text())?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0
    }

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
            compactHtml = compactHtml,
            title = title,
            hasFirstPost = post != null,
        )

    private companion object {
        val NUMBER = Regex("[0-9]+(\\.[0-9]+)?")
        val VOTES = Regex("([0-9][0-9,]*)\\s*Votes?")
        val IN_BRACKETS = Regex("\\(([0-9][0-9,]*)\\)")
    }
}
