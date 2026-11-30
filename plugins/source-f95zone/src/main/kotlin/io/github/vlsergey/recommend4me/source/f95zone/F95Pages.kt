package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.BrowserTracking
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.SourceContext
import java.net.URI
import org.jsoup.Jsoup

/**
 * The pages of f95zone the browser sends: the thread pages, their reviews, the latest updates page with the names of
 * the tags.
 */
class F95Pages(private val client: SourceClient, private val reading: ReviewReading) : BrowserTracking {

    override val capturePatterns =
        listOf(
            Regex("https://f95zone\\.to/threads/[^/?#]+/.*"),
            Regex("https://f95zone\\.to/sam/latest_alpha/.*"),
        )

    /** Raised from the thread parser's own version: a kept page is read again when either changes. */
    override val parserVersion = ThreadPageParser.VERSION

    override fun capture(page: CapturedPage, context: SourceContext): List<Long> {
        val path = runCatching { URI(page.url).path }.getOrDefault("")
        val match = if (path.startsWith(LATEST_UPDATES)) null else F95Zone.THREAD.find(path)
        return when {
            path.startsWith(LATEST_UPDATES) -> dictionary(page, context)
            match == null -> emptyList()
            REVIEWS.containsMatchIn(match.groupValues[2]) -> reviews(match.groupValues[1], page, context)
            // A later page of the thread: its first post is another's, not the game's
            LATER_PAGE.matches(match.groupValues[2]) -> emptyList()
            else -> thread(match.groupValues[1], page, context)
        }
    }

    /** The latest updates page: the names of the tags and the prefixes. No game is touched. */
    private fun dictionary(page: CapturedPage, context: SourceContext): List<Long> {
        F95Client.parseDictionary(page.html, client.json)?.let { TagNames(context).replace(it) }
        return emptyList()
    }

    /** A page of the reviews of a known game, the site's thread [site]. */
    private fun reviews(site: String, page: CapturedPage, context: SourceContext): List<Long> {
        val id = context.items.idOf(site) ?: return emptyList()
        F95Reviews(context, client.of(context), ReviewQueue(context.database))
            .save(id, ReviewPageParser.parse(page.html))
        return listOf(id)
    }

    /** The first page of the game's thread [site]: the game written, made known by its title when it is not. */
    private fun thread(site: String, page: CapturedPage, context: SourceContext): List<Long> {
        val parsed = ThreadPageParser.parse(page.html)
        // Not the game's page — an error or a login page: nothing of it written, the game left as it is
        val id = if (parsed.hasFirstPost) known(site, parsed, page, context) else null
        if (id == null) return emptyList()
        // A kept copy read again by a newer parser carries no session and no title of its own
        val kept = Jsoup.parse(page.html).body().hasAttr("data-compact")
        F95Games(context, F95Threads(context.database), reading::wanted)
            .fromThread(id, parsed, F95Client.isLoggedIn(page.html), page.capturedAt, fresh = !kept)
        return listOf(id)
    }

    /**
     * The number of the game of the thread [site] if it is known, a game not known yet made known by the page's title;
     * none of a page without one.
     */
    private fun known(site: String, parsed: ThreadPage, page: CapturedPage, context: SourceContext): Long? {
        val title = parsed.title
        return context.items.idOf(site)
            ?: title?.let {
                val head = ItemHead(site, F95Client.threadUrl(site.toLong()), it.name, it.version ?: "")
                context.items.upsert(head, page.capturedAt).id
            }
    }

    companion object {
        /** The path of the latest updates page, which carries the names of the tags. */
        private const val LATEST_UPDATES = "/sam/latest_alpha"

        /** A page of a thread's reviews: "reviews/", "reviews/page-2"; "br-reviews/" of the site before 2026-11. */
        private val REVIEWS = Regex("^(br-)?reviews(/|$)")

        /** "page-2" and on: a later page of a thread, after "/threads/<…>/". */
        private val LATER_PAGE = Regex("^page-(?!1(?:/|$))\\d+/?.*")
    }
}
