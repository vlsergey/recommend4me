package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.BrowserTracking
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.ParsedPage
import io.github.vlsergey.recommend4me.source.SourceContext
import java.net.URI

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

    override fun pageKeyGroup(key: String): String = key.substringBefore('|')

    override fun pageKeys(page: CapturedPage): List<String> = read(page, null).keys

    override fun capture(page: CapturedPage, context: SourceContext): List<Long> = captureWithKeys(page, context).items

    override fun captureWithKeys(page: CapturedPage, context: SourceContext): ParsedPage = read(page, context)

    /** Without a context, a migration or cleanup reads the same facts without writing the game's data. */
    private fun read(page: CapturedPage, context: SourceContext?): ParsedPage {
        val path = runCatching { URI(page.url).path }.getOrDefault("")
        val match = F95Zone.THREAD.find(path)
        return when {
            path.startsWith(LATEST_UPDATES) -> dictionary(page, context)
            match == null -> EMPTY
            REVIEWS.containsMatchIn(match.groupValues[2]) -> reviews(match.groupValues[1], page, context)
            // A later page of the thread: its first post is another's, not the game's
            LATER_PAGE.matches(match.groupValues[2]) -> EMPTY
            // A link to a particular reply can have a different post first. Never discard it or rely on it.
            context == null && match.groupValues[2] !in FIRST_PAGE -> EMPTY
            else -> thread(match.groupValues[1], match.groupValues[2], page, context)
        }
    }

    private fun dictionary(page: CapturedPage, context: SourceContext?): ParsedPage {
        val dictionary = F95Client.parseDictionary(page.html, client.json) ?: return EMPTY
        if (context != null) TagNames(context).replace(dictionary)
        return ParsedPage(emptyList(), F95PageKeys.dictionary(dictionary))
    }

    /** A page of the reviews of a known game, the site's thread [site]. */
    private fun reviews(site: String, page: CapturedPage, context: SourceContext?): ParsedPage {
        val parsed = ReviewPageParser.parse(page.html)
        if (parsed.reviews.isEmpty()) return EMPTY
        val id = context?.let { it.items.idOf(site) ?: throw PageNotReady("Reviews awaiting their game") }
        if (context != null && id != null)
            F95Reviews(context, client.of(context), ReviewQueue(context.database)).save(id, parsed)
        return ParsedPage(listOfNotNull(id), F95PageKeys.reviews(site, parsed))
    }

    /** The first page of the game's thread [site]: the game written, made known by its title when it is not. */
    private fun thread(site: String, suffix: String, page: CapturedPage, context: SourceContext?): ParsedPage {
        val parsed = ThreadPageParser.parse(page.html)
        if (!parsed.hasFirstPost) return EMPTY
        val loggedIn = F95Client.isLoggedIn(page.html)
        val id = context?.let { known(site, parsed, page, it) }
        if (context != null && id != null)
            F95Games(context, F95Threads(context.database), reading::wanted)
                .fromThread(id, parsed, loggedIn, page.capturedAt, parsed.fresh)
        val keys =
            if (suffix in FIRST_PAGE && (context == null || id != null))
                F95PageKeys.thread(site, parsed, parsed.fresh, loggedIn)
            else emptyList()
        return ParsedPage(listOfNotNull(id), keys)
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
        private val EMPTY = ParsedPage(emptyList())
        private val FIRST_PAGE = setOf("", "page-1", "page-1/")

        /** The path of the latest updates page, which carries the names of the tags. */
        private const val LATEST_UPDATES = "/sam/latest_alpha"

        /** A page of a thread's reviews: "reviews/", "reviews/page-2"; "br-reviews/" of the site before 2026-11. */
        private val REVIEWS = Regex("^(br-)?reviews(/|$)")

        /** "page-2" and on: a later page of a thread, after "/threads/<…>/". */
        private val LATER_PAGE = Regex("^page-(?!1(?:/|$))\\d+/?.*")
    }
}
