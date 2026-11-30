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
 * scenario says what a site answers at an address — a page its plugin keeps saved ([answers]) —; every other address is
 * a page the site has not (404), as a site answers it. What was asked is kept, in order ([asked]).
 */
class FakeSites : ClientHttpRequestFactory {
    private val pages = ConcurrentHashMap<String, Pair<ByteArray, MediaType>>()

    /** Every address asked, in order. */
    val asked: MutableList<String> = CopyOnWriteArrayList()

    /** The site answers the [address] with the [body] of the [type]. */
    fun answers(address: String, body: ByteArray, type: MediaType) {
        pages[address] = body to type
    }

    /** Every answer forgotten, every address asked too: a scenario of its own sites. */
    fun forget() {
        pages.clear()
        asked.clear()
    }

    override fun createRequest(uri: URI, httpMethod: HttpMethod): ClientHttpRequest {
        asked += uri.toString()
        val page = pages[uri.toString()]
        val response =
            if (page == null) MockClientHttpResponse(ByteArray(0), HttpStatus.NOT_FOUND)
            else MockClientHttpResponse(page.first, HttpStatus.OK).apply { headers.contentType = page.second }
        return MockClientHttpRequest(httpMethod, uri).apply { setResponse(response) }
    }
}
