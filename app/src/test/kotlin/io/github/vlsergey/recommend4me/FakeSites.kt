package io.github.vlsergey.recommend4me

import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.mock.http.client.MockClientHttpRequest
import org.springframework.mock.http.client.MockClientHttpResponse

/**
 * THE SITES OF THE TESTS, as a plugin asks them itself ([io.github.vlsergey.recommend4me.source.SiteHttp]): the client
 * of the sites the application gives its plugins is of this factory of requests, no request leaving the machine. A
 * scenario says what a site answers at an address — a page its plugin keeps saved ([answers]), or that it sends the
 * request on to another ([redirects]) —; every other address is a page the site has not (404), as a site answers it.
 * What was asked is kept, in order ([asked]).
 */
class FakeSites : ClientHttpRequestFactory {
    private val pages = ConcurrentHashMap<String, Pair<ByteArray, MediaType>>()
    private val onward = ConcurrentHashMap<String, String>()

    /** Every address asked, in order. */
    val asked: MutableList<String> = CopyOnWriteArrayList()

    /** The site answers the [address] with the [body] of the [type]. */
    fun answers(address: String, body: ByteArray, type: MediaType) {
        pages[address] = body to type
    }

    /** The site sends a request of the [address] on to the address [to] (302). */
    fun redirects(address: String, to: String) {
        onward[address] = to
    }

    /** The answer of the [address] forgotten: the site has no page there. */
    fun forget(address: String) {
        pages.remove(address)
        onward.remove(address)
    }

    /** Every answer forgotten, every address asked too: a scenario of its own sites. */
    fun forget() {
        pages.clear()
        onward.clear()
        asked.clear()
    }

    override fun createRequest(uri: URI, httpMethod: HttpMethod): ClientHttpRequest {
        asked += uri.toString()
        val page = pages[uri.toString()]
        val to = onward[uri.toString()]
        val response =
            when {
                to != null ->
                    MockClientHttpResponse(ByteArray(0), HttpStatus.FOUND).apply { headers.location = URI(to) }
                page == null -> MockClientHttpResponse(ByteArray(0), HttpStatus.NOT_FOUND)
                else -> MockClientHttpResponse(page.first, HttpStatus.OK).apply { headers.contentType = page.second }
            }
        return MockClientHttpRequest(httpMethod, uri).apply { setResponse(response) }
    }
}
