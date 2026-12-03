package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.SourceSettings
import io.github.vlsergey.recommend4me.source.page
import java.io.IOException
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/** One entry of the "latest updates" feed. */
data class FeedItem(
    val threadId: Long,
    val title: String,
    val creator: String,
    val version: String,
    val views: Long,
    val likes: Int,
    val rating: Double,
    val prefixIds: List<Int>,
    val tagIds: List<Int>,
    val coverUrl: String?,
    val screenshotUrls: List<String>,
    val updatedAt: Instant,
)

data class FeedPage(val items: List<FeedItem>, private val page: Int, val totalPages: Int)

data class SitePrefix(val id: Int, val name: String, val group: String?)

/** Tag and prefix names; published only to logged-in users on the "latest updates" page. */
data class SiteDictionary(val tags: Map<Int, String>, val prefixes: List<SitePrefix>)

data class FetchedPage(val html: String, val loggedIn: Boolean)

/** A request to the site that failed; [status], the HTTP status the site answered with, if it answered. */
class F95Exception(message: String, cause: Throwable? = null, val status: Int? = null) : IOException(message, cause)

/**
 * Talks to f95zone.to. Every request waits for the configured delay after the previous one and backs off on rate
 * limiting, so the site is not hammered by the background work. The cookie of a logged-in session, the user agent and
 * the delay are the source's settings.
 */
class F95Client(
    private val settings: SourceSettings,
    /** The client the site is asked by (SiteClient): the fake sites in the tests. */
    private val http: RestClient,
    private val json: JsonMapper,
) {

    private var lastRequestAt = 0L

    val userAgent: String
        get() = settings.get(USER_AGENT)?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT

    val cookie: String?
        get() = settings.get(COOKIE)?.takeIf { it.isNotBlank() }

    private val delayMs: Long
        get() = settings.get(REQUEST_DELAY_MS)?.toLongOrNull() ?: 1500

    fun fetchFeedPage(page: Int, rows: Int = FEED_ROWS): FeedPage {
        val body = get("$BASE/sam/latest_alpha/latest_data.php?cmd=list&cat=games&page=$page&sort=date&rows=$rows")
        return parseFeed(json.readTree(body))
    }

    fun fetchThread(threadId: Long): FetchedPage {
        val html = get(threadUrl(threadId))
        return FetchedPage(html, isLoggedIn(html))
    }

    /**
     * A page of the thread's reviews, of every version newest first: the reviews' page shows the latest version's alone
     * unless sorted (the site's reviews of 2026-11).
     */
    fun fetchReviews(threadId: Long, page: Int): String =
        get("$BASE/threads/$threadId/reviews/" + (if (page > 1) "page-$page" else "") + "?sort=newest")

    /** Null when the cookie is missing or not accepted, since the page is for members only. */
    fun fetchDictionary(): SiteDictionary? = parseDictionary(get("$BASE/sam/latest_alpha/"), json)

    /** The body of the page at [url]; the answers that pass by themselves asked again, up to [MAX_RETRIES] times. */
    private fun get(url: String): String {
        var attempt = 0
        while (true) {
            val failed =
                when (val answer = request(url)) {
                    is Answer.Body -> return answer.text
                    is Answer.Failed -> answer
                }
            if (!failed.passing || ++attempt > MAX_RETRIES) throw failed.error
            backoff(attempt, url, failed.reason)
        }
    }

    /** One request to the site, after the pause owed to it. */
    private fun request(url: String): Answer {
        throttle()
        val headers =
            mapOf("User-Agent" to userAgent, "Accept-Language" to "en-US,en;q=0.9") +
                listOfNotNull(cookie?.let { "Cookie" to it })
        val answer = http.page(url, headers)
        val status = answer.status
        return when {
            status == null ->
                Answer.Failed(
                    F95Exception("Request to $url failed: ${answer.failure}"),
                    answer.failure.orEmpty(),
                    passing = true,
                )
            answer.ok -> Answer.Body(answer.body.orEmpty())
            else ->
                Answer.Failed(
                    F95Exception("HTTP $status from $url", status = status),
                    "HTTP $status",
                    status in PASSING,
                )
        }
    }

    /** What the site answered a request with. */
    private sealed interface Answer {
        /** The page asked for. */
        class Body(val text: String) : Answer

        /**
         * A failure: [error] to throw, [reason] to log; [passing] when it passes by itself — rate limiting, a gateway's
         * trouble, a connection lost — and is worth asking again.
         */
        class Failed(val error: F95Exception, val reason: String, val passing: Boolean) : Answer
    }

    @Synchronized
    private fun throttle() {
        val wait = lastRequestAt + delayMs - System.currentTimeMillis()
        if (wait > 0) Thread.sleep(wait)
        lastRequestAt = System.currentTimeMillis()
    }

    /**
     * The wait before the [attempt]th request again of a failure that passes: [BACKOFF_PAUSES] pauses of the site's
     * ([delayMs]), doubled at every attempt — of the default pause 15 s, 30 s, 60 s; none of a pause the user set to
     * none.
     */
    private fun backoff(attempt: Int, url: String, reason: String) {
        val wait = Duration.ofMillis(delayMs * BACKOFF_PAUSES shl (attempt - 1))
        log.warn("{} on {}, retrying in {} s", reason, url, wait.toSeconds())
        Thread.sleep(wait)
    }

    companion object {
        private val log = LoggerFactory.getLogger(F95Client::class.java)

        const val BASE = "https://f95zone.to"
        const val FEED_ROWS = 90
        private const val MAX_RETRIES = 3

        /** How many of the site's pauses the first wait after a failure that passes is. */
        private const val BACKOFF_PAUSES = 10

        /** The status of a page answered. */
        private const val HTTP_OK = 200

        /** The statuses that pass by themselves: too many requests, and a gateway's trouble. */
        private val PASSING = setOf(429, 502, 503, 504)

        const val COOKIE = "cookie"
        const val USER_AGENT = "userAgent"
        const val REQUEST_DELAY_MS = "requestDelayMs"
        const val MAX_PAGES = "maxPagesPerSync"

        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

        fun threadUrl(threadId: Long) = "$BASE/threads/$threadId/"

        fun isLoggedIn(html: String) = html.contains("data-logged-in=\"true\"")

        fun parseFeed(root: JsonNode): FeedPage {
            if (root.path("status").asString() != "ok") {
                throw F95Exception("Feed answered with status '${root.path("status").asString()}'")
            }
            val msg = root.path("msg")
            val items =
                msg.path("data").values().map { node ->
                    FeedItem(
                        threadId = node.path("thread_id").asLong(),
                        title = node.path("title").asString(),
                        creator = node.path("creator").asString(),
                        version = node.path("version").asString(),
                        views = node.path("views").asLong(),
                        likes = node.path("likes").asInt(),
                        rating = node.path("rating").asDouble(),
                        prefixIds = node.path("prefixes").values().map { it.asInt() },
                        tagIds = node.path("tags").values().map { it.asInt() },
                        coverUrl = node.path("cover").asString().takeIf { it.isNotBlank() },
                        screenshotUrls = node.path("screens").values().map { it.asString() },
                        updatedAt = Instant.ofEpochSecond(node.path("ts").asLong()),
                    )
                }
            val pagination = msg.path("pagination")
            return FeedPage(items, pagination.path("page").asInt(1), pagination.path("total").asInt(1))
        }

        fun parseDictionary(html: String, json: JsonMapper): SiteDictionary? {
            val start = latestUpdatesStart(html) ?: return null
            val root = json.readTree(html.substring(start, matchingBrace(html, start) + 1))
            val tags =
                root.path("tags").properties().associate { (id, name) -> id.toInt() to unescapeHtml(name.asString()) }
            // Prefixes are grouped per category (games, comics ...); only games matter here
            val prefixes =
                root.path("prefixes").path("games").values().flatMap { group ->
                    val groupName = group.path("name").asString()
                    group.path("prefixes").values().map {
                        SitePrefix(it.path("id").asInt(), unescapeHtml(it.path("name").asString()), groupName)
                    }
                }
            return SiteDictionary(tags, prefixes)
        }

        /** Index of the brace opening the object of the tag and prefix names; null on a page without it. */
        private fun latestUpdatesStart(html: String): Int? {
            val marker = html.indexOf("var latestUpdates")
            return if (marker < 0) null else html.indexOf('{', marker).takeIf { it >= 0 }
        }

        /** Index of the brace closing the JSON object that starts at [start], honoring string literals. */
        private fun matchingBrace(text: String, start: Int): Int {
            var depth = 0
            var inString = false
            var i = start
            while (i < text.length) {
                val c = text[i]
                if (inString) {
                    if (c == '\\') i++ else if (c == '"') inString = false
                } else
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> if (--depth == 0) return i
                    }
                i++
            }
            throw F95Exception("Unterminated latestUpdates object")
        }

        private fun unescapeHtml(s: String) = org.jsoup.parser.Parser.unescapeEntities(s, false)

        /** The feed links previews; the original lies under the same path on the attachments host. */
        fun originalOf(url: String): String =
            if (url.startsWith(PREVIEW_HOST)) ORIGINAL_HOST + url.removePrefix(PREVIEW_HOST) else url

        private const val PREVIEW_HOST = "https://preview.f95zone.to/"
        private const val ORIGINAL_HOST = "https://attachments.f95zone.to/"
    }
}
