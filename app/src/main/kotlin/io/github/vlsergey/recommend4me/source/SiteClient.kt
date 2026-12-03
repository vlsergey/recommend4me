package io.github.vlsergey.recommend4me.source

import java.net.http.HttpClient
import java.time.Duration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient

/**
 * THE CLIENT OF THE SITES, THE ONE WAY THE APPLICATION ASKS THE OUTSIDE WORLD (owner, 2026-12-03: "for HTTP access,
 * Spring's client everywhere in the application"): a [RestClient] every plugin is given — the sites' pages, Wikidata —
 * and the application's own downloads of the pictures use. Its requests are the JDK's HTTP client's, [CONNECT_SECONDS]
 * s to connect, [ANSWER_MINUTES] minutes for the whole answer, its body too — Spring closes a body not read by then —,
 * no redirect followed ([asked] follows them, telling where it came to); in the tests the fake sites' (FakeSites, the
 * factory of requests of the tests).
 */
@Configuration
class SiteClient {
    /** The requests of the client, of the JDK's HTTP client. */
    @Bean
    fun siteRequests(): ClientHttpRequestFactory =
        JdkClientHttpRequestFactory(
                HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(CONNECT_SECONDS))
                    .build()
            )
            .apply { setReadTimeout(Duration.ofMinutes(ANSWER_MINUTES)) }

    /** The client of the sites, of the [requests] the application makes. */
    @Bean
    fun sites(requests: ClientHttpRequestFactory): RestClient = RestClient.builder().requestFactory(requests).build()

    private companion object {
        const val CONNECT_SECONDS = 20L

        /**
         * The time of a whole answer, its body read to its end: the original of a picture of a few megabytes takes a
         * minute or two of a CDN giving each connection 120 KB/s; a page or a picture stalling longer is cut.
         */
        const val ANSWER_MINUTES = 5L
    }
}
