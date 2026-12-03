package io.github.vlsergey.recommend4me

import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.ClientHttpResponse
import org.springframework.mock.http.client.MockClientHttpRequest
import org.springframework.mock.http.client.MockClientHttpResponse

/**
 * THE SITES OF THE TESTS, as a plugin asks them itself ([io.github.vlsergey.recommend4me.source.SiteHttp]): the client
 * of the sites the application gives its plugins is of this factory of requests, no request leaving the machine. A
 * scenario says what a site answers at an address — a page its plugin keeps saved ([answers]), or that it sends the
 * request on to another ([redirects]) —, and what it answers a query sent in the body of a request to an address by
 * what the query holds ([answersQuery]); every other address is a page the site has not (404), as a site answers it.
 * What was asked is kept, in order ([asked]), the queries too ([queried]).
 */
class FakeSites : ClientHttpRequestFactory {
    private val pages = ConcurrentHashMap<String, Pair<ByteArray, MediaType>>()
    private val onward = ConcurrentHashMap<String, String>()

    /** The answers of the queries sent in a body: the address, what the query holds, the answer and its type. */
    private val queries = CopyOnWriteArrayList<Query>()

    private class Query(val address: String, val holding: String, val body: ByteArray, val type: MediaType)

    /** Every address asked, in order. */
    val asked: MutableList<String> = CopyOnWriteArrayList()

    /** Every query sent in a body, in order. */
    val queried: MutableList<String> = CopyOnWriteArrayList()

    /** The site answers a query sent to the [address] in a body holding [holding] with the [body] of the [type]. */
    fun answersQuery(address: String, holding: String, body: ByteArray, type: MediaType) {
        queries += Query(address, holding, body, type)
    }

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
        queries.clear()
        asked.clear()
        queried.clear()
    }

    override fun createRequest(uri: URI, httpMethod: HttpMethod): ClientHttpRequest {
        asked += uri.toString()
        if (httpMethod == HttpMethod.POST) return QueryRequest(uri)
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

    /** A request whose answer is chosen by the query its body holds, once it is sent. */
    private inner class QueryRequest(uri: URI) : MockClientHttpRequest(HttpMethod.POST, uri) {
        override fun executeInternal(): ClientHttpResponse {
            val sent = URLDecoder.decode(bodyAsString, Charsets.UTF_8)
            queried += sent
            val query = queries.firstOrNull { it.address == uri.toString() && it.holding in sent }
            return if (query == null) MockClientHttpResponse(ByteArray(0), HttpStatus.NOT_FOUND)
            else MockClientHttpResponse(query.body, HttpStatus.OK).apply { headers.contentType = query.type }
        }
    }
}
