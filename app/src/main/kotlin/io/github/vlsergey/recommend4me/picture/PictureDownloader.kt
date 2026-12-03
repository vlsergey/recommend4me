package io.github.vlsergey.recommend4me.picture

import io.github.vlsergey.recommend4me.source.SiteClient
import io.github.vlsergey.recommend4me.source.asked
import java.io.IOException
import java.net.HttpURLConnection
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

/**
 * A picture download that failed; [status], the HTTP status the host answered with, if it answered; [cause], what
 * failed under it, if anything did.
 */
class PictureException(message: String, val status: Int? = null, cause: Throwable? = null) : IOException(message, cause)

/**
 * Downloads pictures from the image hosts of the sites by the client of the sites ([SiteClient]): no throttle (a CDN),
 * the headers the source asks for, the host's redirects followed, and a body that stalls cut as the client cuts every
 * answer, by its time of a whole answer.
 */
@Component
class PictureDownloader(private val http: RestClient) {
    /**
     * The bytes and the content type. Whatever fails — an address no request can be made of, a host that does not
     * answer, an answer that is no picture — is a [PictureException].
     */
    fun fetch(url: String, headers: Map<String, String>): Pair<ByteArray, String> {
        val agent = if ("User-Agent" in headers) emptyMap() else mapOf("User-Agent" to USER_AGENT)
        val (status, type, bytes) = answer(url, mapOf("Accept" to ACCEPT) + agent + headers)
        val refused =
            when {
                status != HttpURLConnection.HTTP_OK -> PictureException("HTTP $status from $url", status)
                !type.startsWith("image/") -> PictureException("$url is $type, not an image")
                else -> null
            }
        if (refused != null) throw refused
        return bytes to type.substringBefore(';').trim()
    }

    /** The host's answer to the request of [url] with [headers]; a request that cannot be made or fails throws. */
    private fun answer(url: String, headers: Map<String, String>): Triple<Int, String, ByteArray> =
        try {
            http.asked(url, headers) { _, response -> read(response) }
        } catch (e: IllegalArgumentException) {
            throw PictureException(e.message ?: e.javaClass.simpleName, cause = e)
        } catch (e: RestClientException) {
            throw PictureException(e.message ?: e.javaClass.simpleName, cause = e)
        }

    /** The status, the type and the body of the host's answer. */
    private fun read(response: ClientHttpResponse): Triple<Int, String, ByteArray> =
        Triple(
            response.statusCode.value(),
            response.headers.contentType?.toString() ?: "application/octet-stream",
            response.body.readAllBytes(),
        )

    companion object {
        private const val ACCEPT = "image/avif,image/webp,image/png,image/jpeg,image/gif;q=0.9"

        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    }
}
