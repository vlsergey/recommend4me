package io.github.vlsergey.recommend4me.source.f95zone

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** The title of a thread: the game's name and, in the first brackets, its version — "Name [v0.5] [Developer]". */
data class ThreadTitle(val name: String, val version: String?)

/** What the first post of a game thread tells about the game. */
data class ThreadPage(
    /** Prefixes from the thread title: id to name. */
    val prefixes: List<Pair<Int, String>>,
    val tags: List<String>,
    val overview: String?,
    /** Spoilers inside the overview section ("more info", "story" ...). */
    val overviewSpoilers: String?,
    val genre: String?,
    val changelog: String?,
    /** The newest entry of the changelog. */
    val changelogLatest: String?,
    val developerNotes: String?,
    /** Short "Label: value" lines such as OS, Language, Censored. */
    val attributes: Map<String, String>,
    /** Average of the users' star ratings shown in the thread header. */
    val ratingAverage: Double?,
    /** How many users rated the game ("33 Votes"). */
    val ratingCount: Int?,
    /** How many written reviews the game has ("Reviews (33)"). */
    val reviewCount: Int?,
    /** Spoilers were hidden because the page was fetched without a logged-in session. */
    val spoilersHidden: Boolean,
    /**
     * A stored copy made before the header's rating was read from the right place: its rating is unknown, and the page
     * is to be downloaded again.
     */
    val headerOutdated: Boolean,
    /** True on a full download. A saved compact copy carries a data-compact marker. */
    val fresh: Boolean,
    /** Compact HTML (title, tags, first post) kept to re-parse later without downloading again. */
    val compactHtml: String,
    /** The title of the thread, its prefixes left out; null without one. */
    val title: ThreadTitle?,
    /**
     * The page has the thread's first post. Without it — an error or a login page answered with 200, the site's markup
     * changed — the page says nothing of the game, and nothing of it is to be written: not that its texts are empty.
     */
    val hasFirstPost: Boolean,
) {
    /** Split the attribute values once for both the written fields and the saved page's keys. */
    internal val attributeFacets = F95Games.attributeFacets(attributes)
}

/**
 * Parses a thread page of f95zone.
 *
 * The first post is a free-form BB-code text, but game threads follow a template: bold labels followed by a colon
 * ("**Overview**:", "**Genre**:", "**Changelog**:" ...) with the value either inline or inside a spoiler. The post is
 * flattened into a stream of labels, text and spoilers which is then folded into sections.
 */
object ThreadPageParser {

    /**
     * Marks the compact copies whose header holds the thread's own rating (see
     * [headerOutdated][ThreadPage.headerOutdated]).
     */
    internal const val COMPACT_VERSION = "2"

    fun parse(html: String): ThreadPage {
        val doc = Jsoup.parse(html, "https://f95zone.to/")
        val header = ThreadHeader(doc)
        // A /post-N link can land on a later page. Its first message belongs to the discussion.
        val canonical = doc.head().selectFirst("link[rel=canonical]")?.attr("href").orEmpty()
        val wrapper = if (LATER.containsMatchIn(canonical)) null else doc.selectFirst("article.message-body .bbWrapper")
        if (wrapper == null) return header.page(null, "")
        // Kept before the post is read: reading it takes the colons after its labels off the text
        val compactHtml = compactHtml(header, wrapper)
        return header.page(SectionFolder().fold(PostTokens.of(wrapper)), compactHtml)
    }

    private val LATER = Regex("""/threads/[^/]+/page-(?!1(?:[/?#]|$))\d+(?:[/?#]|$)""")

    /** The page cut to what is read of it — the header and the first post — kept to be read again by a newer parser. */
    private fun compactHtml(header: ThreadHeader, wrapper: Element): String = buildString {
        append("<html><body data-compact=\"").append(COMPACT_VERSION).append("\">\n")
        header.titleElement?.let { append("<div class=\"p-title\">").append(it.outerHtml()).append("</div>\n") }
        header.pageAction?.let { append(it.outerHtml()).append("\n") }
        header.reviewsTab?.let { append("<div class=\"tabs\">").append(it.outerHtml()).append("</div>\n") }
        append("<div class=\"tagGroup\"><span class=\"js-tagList\">")
        header.tagElements.forEach { append(it.outerHtml()) }
        append("</span></div>\n<article class=\"message-body\">").append(wrapper.outerHtml()).append("</article>\n")
        append("</body></html>\n")
    }
}
