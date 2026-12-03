package io.github.vlsergey.recommend4me.source

import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import java.time.Instant
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.HttpHeaders
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient

/**
 * HOW A PLUGIN ASKS A SITE ITSELF (owner, 2026-11-30: the plugins' clients on RestClient, mocked in the tests): a
 * [RestClient] made of the builder the application gives where it gives one — in the tests the fake sites, answering
 * the pages a scenario saved —, else of [builder]: 20 s to connect, 60 s for an answer. A plugin's auto-configuration
 * takes `ObjectProvider<RestClient.Builder>` and makes its client of it ([client]). The client follows no redirect:
 * [page] does, and tells where it came to.
 */
object SiteHttp {
    private val CONNECT: Duration = Duration.ofSeconds(20)
    private val READ: Duration = Duration.ofSeconds(60)

    /** The client of the sites of the builder the application gives [sites], else of [builder]. */
    fun client(sites: ObjectProvider<RestClient.Builder>): RestClient = sites.getIfAvailable(::builder).build()

    /** The builder of a client of the sites, as the application's own is made. */
    fun builder(): RestClient.Builder =
        RestClient.builder()
            .requestFactory(
                JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                            .followRedirects(HttpClient.Redirect.NEVER)
                            .connectTimeout(CONNECT)
                            .build()
                    )
                    .apply { setReadTimeout(READ) }
            )
}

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
 * The page at [url] asked of its site with the [headers], the site's redirects followed: whatever the site answers, its
 * status and body — never thrown for a status, as RestClient does by itself —; a request that got no answer its
 * failure.
 */
fun RestClient.page(url: String, headers: Map<String, String>): SiteAnswer {
    var address = url
    repeat(MAX_REDIRECTS) {
        val answer =
            try {
                get()
                    .uri(URI.create(address))
                    .headers { h -> headers.forEach { (k, v) -> h.set(k, v) } }
                    .exchange { _, response ->
                        val next = response.headers.getFirst(HttpHeaders.LOCATION)
                        if (response.statusCode.is3xxRedirection && next != null) {
                            address = URI.create(address).resolve(next).toString()
                            null
                        } else {
                            val charset = response.headers.contentType?.charset ?: Charsets.UTF_8
                            val body = String(response.body.readAllBytes(), charset)
                            SiteAnswer(address, response.statusCode.value(), body, null)
                        }
                    }
            } catch (e: ResourceAccessException) {
                SiteAnswer(address, null, null, e.message ?: e.javaClass.simpleName)
            }
        if (answer != null) return answer
    }
    return SiteAnswer(address, null, null, "more than $MAX_REDIRECTS redirects from $url")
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
