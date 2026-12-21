package io.github.vlsergey.recommend4me.source

import java.net.URI
import java.time.Duration
import java.time.Instant
import org.springframework.http.HttpHeaders
import org.springframework.http.client.ClientHttpResponse
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient

/*
 * HOW THE APPLICATION ASKS THE OUTSIDE WORLD (owner, 2026-12-03: "for HTTP access, Spring's client everywhere in the
 * application, not the plugins'"): the one [RestClient] the application gives every plugin and its own downloads
 * (source/SiteClient.kt) — in the tests of the fake sites, answering what a scenario saved. It follows no redirect:
 * [asked] does, and tells where it came to.
 */

/** A site refused an automatic download with HTTP 429. It may give no indication of when to retry. */
class SiteRateLimited : RuntimeException()

/**
 * What a site answered a request with: its [status] and its [body], read as the answer's charset says or as UTF-8, at
 * the address [url] the site's redirects led to; or, of a request that got no answer — a connection refused, lost,
 * timed out —, its [failure] alone.
 */
class SiteAnswer(val url: String, val status: Int?, val body: String?, val failure: String?) {
    val ok: Boolean
        get() = status == HTTP_OK

    /**
     * The body of the page; none of a page the site has not (404). Any other answer fails, saying what the site
     * answered: asked to wait (429), another status, no answer.
     */
    fun found(): String? =
        when (status) {
            HTTP_OK -> body
            HTTP_NOT_FOUND -> null
            TOO_MANY_REQUESTS -> error("the site asks to wait before the next request (429): $url")
            null -> error("no answer of $url: $failure")
            else -> error("the site answered $status to $url")
        }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_NOT_FOUND = 404
        const val TOO_MANY_REQUESTS = 429
    }
}

/**
 * The answer at [url] asked of its site with the [headers], the site's redirects followed, as [read] reads it of the
 * address it came to — of any status: never thrown for a status, as RestClient does by itself. A request that got no
 * answer throws [ResourceAccessException], as more redirects than [MAX_REDIRECTS] do.
 */
fun <T : Any> RestClient.asked(url: String, headers: Map<String, String>, read: (String, ClientHttpResponse) -> T): T {
    var address = url
    repeat(MAX_REDIRECTS) {
        val answer =
            get()
                .uri(URI.create(address))
                .headers { h -> headers.forEach { (k, v) -> h.set(k, v) } }
                .exchange { _, response ->
                    val next = response.headers.getFirst(HttpHeaders.LOCATION)
                    if (response.statusCode.is3xxRedirection && next != null) {
                        address = URI.create(address).resolve(next).toString()
                        null
                    } else read(address, response)
                }
        if (answer != null) return answer
    }
    throw ResourceAccessException("more than $MAX_REDIRECTS redirects from $url")
}

/**
 * The page at [url] asked of its site with the [headers], the site's redirects followed: whatever the site answers, its
 * status and body; a request that got no answer its failure.
 */
fun RestClient.page(url: String, headers: Map<String, String>): SiteAnswer =
    try {
        asked(url, headers) { address, response ->
            val charset = response.headers.contentType?.charset ?: Charsets.UTF_8
            SiteAnswer(address, response.statusCode.value(), String(response.body.readAllBytes(), charset), null)
        }
    } catch (e: ResourceAccessException) {
        SiteAnswer(url, null, null, e.message ?: e.javaClass.simpleName)
    }

/** How many times a site may send a request on before it is taken for a loop. */
private const val MAX_REDIRECTS = 10

/**
 * A SITE ASKED ONE REQUEST AT A TIME, the pause the source's setting [DELAY] says apart — the sites' own asking of
 * anything automated —, saying what asks ([userAgent]). The source lists [setting] among its settings: the user may
 * make the pause longer, or none (a scenario of the tests).
 */
class PacedSite(private val http: RestClient, private val userAgent: String, private val pause: Duration) {
    /** When the last request was sent: the next waits out the pause after it. */
    private var lastRequest: Instant = Instant.EPOCH

    /** The setting of the pause, in milliseconds, of the source's own default. */
    val setting: SettingDef
        get() = SettingDef(DELAY, SettingKind.NUMBER, default = pause.toMillis().toString())

    /** The page at [url], once the pause the [settings] say has passed since the last request. */
    @Synchronized
    fun page(url: String, settings: SourceSettings): SiteAnswer {
        val delay = settings.get(DELAY)?.toLongOrNull()?.let(Duration::ofMillis) ?: pause
        val wait = Duration.between(Instant.now(), lastRequest.plus(delay))
        if (!wait.isNegative) Thread.sleep(wait.toMillis())
        try {
            return http.page(url, mapOf("User-Agent" to userAgent))
        } finally {
            lastRequest = Instant.now()
        }
    }

    companion object {
        /** The key of the setting of the pause between two requests, in milliseconds. */
        const val DELAY = "requestDelayMs"
    }
}
