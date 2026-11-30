package io.github.vlsergey.recommend4me.source

import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient

/**
 * HOW A PLUGIN ASKS A SITE ITSELF (owner, 2026-11-30: the plugins' clients on RestClient, mocked in the tests): a
 * [RestClient] made of the builder the application gives where it gives one — in the tests the fake sites, answering
 * the pages a scenario saved —, else of [builder]: redirects followed, 20 s to connect, 60 s for an answer. A plugin's
 * auto-configuration takes `ObjectProvider<RestClient.Builder>` and builds `getIfAvailable(SiteHttp::builder)`.
 */
object SiteHttp {
    private val CONNECT: Duration = Duration.ofSeconds(20)
    private val READ: Duration = Duration.ofSeconds(60)

    /** The builder of a client of the sites, as the application's own is made. */
    fun builder(): RestClient.Builder =
        RestClient.builder()
            .requestFactory(
                JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                            .followRedirects(HttpClient.Redirect.NORMAL)
                            .connectTimeout(CONNECT)
                            .build()
                    )
                    .apply { setReadTimeout(READ) }
            )
}

/**
 * What a site answered a request with: its [status] and its [body], read as the answer's charset says or as UTF-8; or,
 * of a request that got no answer — a connection refused, lost, timed out —, its [failure] alone.
 */
class SiteAnswer(val status: Int?, val body: String?, val failure: String?) {
    val ok: Boolean
        get() = status == HTTP_OK

    private companion object {
        const val HTTP_OK = 200
    }
}

/**
 * The page at [url] asked of its site with the [headers]: whatever the site answers, its status and body — never thrown
 * for a status, as RestClient does by itself —; a request that got no answer its failure.
 */
fun RestClient.page(url: String, headers: Map<String, String> = emptyMap()): SiteAnswer =
    try {
        get()
            .uri(URI.create(url))
            .headers { h -> headers.forEach { (k, v) -> h.set(k, v) } }
            .exchange { _, response ->
                val charset = response.headers.contentType?.charset ?: Charsets.UTF_8
                SiteAnswer(response.statusCode.value(), String(response.body.readAllBytes(), charset), null)
            }
    } catch (e: ResourceAccessException) {
        SiteAnswer(null, null, e.message ?: e.javaClass.simpleName)
    }
