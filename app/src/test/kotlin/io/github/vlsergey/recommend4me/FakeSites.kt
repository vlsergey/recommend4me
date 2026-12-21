package io.github.vlsergey.recommend4me

import java.net.ConnectException
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.ClientHttpResponse
import org.springframework.mock.http.client.MockClientHttpRequest
import org.springframework.mock.http.client.MockClientHttpResponse

/**
 * THE SITES OF THE TESTS, as the application asks them (its client of the sites, SiteClient): the client of the sites
 * is of this factory of requests, no request leaving the machine. A scenario says what a site answers at an address — a
 * page its plugin keeps saved ([answers]), that it sends the request on to another ([redirects]), or that it does not
 * answer the first requests at all ([silentAt]) —, and what it answers a query sent in the body of a request to an
 * address by what the query holds ([answersQuery]); every other address is a page the site has not (404), as a site
 * answers it. What was asked is kept, in order ([asked]), the queries too ([queried]).
 */
class FakeSites : ClientHttpRequestFactory {
    private val pages = ConcurrentHashMap<String, () -> ClientHttpResponse>()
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
        pages[address] = { MockClientHttpResponse(body, HttpStatus.OK).apply { headers.contentType = type } }
    }

    /** Replay a captured text response, including repeated headers. Each request reads a fresh body stream. */
    fun recorded(address: String, response: String) {
        val lines = response.substringBefore("\n\n").lines()
        val status = HttpStatus.valueOf(lines.first().split(' ')[1].toInt())
        val body = response.substringAfter("\n\n").toByteArray()
        pages[address] = {
            MockClientHttpResponse(body, status).apply {
                lines.drop(1).forEach { line ->
                    headers.add(line.substringBefore(':'), line.substringAfter(':').trim())
                }
            }
        }
    }

    /** How many requests of an address are left the site does not answer — the connection refused —, by address. */
    private val silent = ConcurrentHashMap<String, Int>()

    /**
     * The first [times] requests of the [address] get no answer, the connection refused as of a site down; the next
     * ones are answered as the site answers.
     */
    fun silentAt(address: String, times: Int) {
        silent[address] = times
    }

    /** How many requests of an address are left the site answers busy (503), by address. */
    private val busy = ConcurrentHashMap<String, Int>()

    /**
     * The first [times] requests of the [address] answered busy (503), to be asked again at once (Retry-After: 0); the
     * next ones are answered as the site answers.
     */
    fun busyAt(address: String, times: Int) {
        busy[address] = times
    }

    /** The site sends a request of the [address] on to the address [to] (302). */
    fun redirects(address: String, to: String) {
        onward[address] = to
    }

    /** The answer of the [address] forgotten: the site has no page there. */
    fun forget(address: String) {
        pages.remove(address)
        onward.remove(address)
        silent.remove(address)
        busy.remove(address)
    }

    /** Every answer forgotten, every address asked too: a scenario of its own sites. */
    fun forget() {
        pages.clear()
        onward.clear()
        silent.clear()
        busy.clear()
        queries.clear()
        asked.clear()
        queried.clear()
    }

    override fun createRequest(uri: URI, httpMethod: HttpMethod): ClientHttpRequest {
        asked += uri.toString()
        return when {
            httpMethod == HttpMethod.POST -> QueryRequest(uri)
            unanswered(uri.toString()) -> UnansweredRequest(uri)
            taken(busy, uri.toString()) ->
                MockClientHttpRequest(httpMethod, uri).apply {
                    setResponse(
                        MockClientHttpResponse(ByteArray(0), HttpStatus.SERVICE_UNAVAILABLE).apply {
                            headers.set(HttpHeaders.RETRY_AFTER, "0")
                        }
                    )
                }
            else -> MockClientHttpRequest(httpMethod, uri).apply { setResponse(responseTo(uri)) }
        }
    }

    /** Whether the request of the [address] is one of those the site does not answer: taken off their count if so. */
    private fun unanswered(address: String): Boolean = taken(silent, address)

    /** Whether the [address] is among the [counted] for a request more: taken off its count if so. */
    private fun taken(counted: ConcurrentHashMap<String, Int>, address: String): Boolean {
        val left = counted.computeIfPresent(address) { _, n -> n - 1 } ?: return false
        if (left == 0) counted.remove(address, 0)
        return true
    }

    /** What the site answers a GET of the [uri]: a page it has, a request sent on, or none (404). */
    private fun responseTo(uri: URI): ClientHttpResponse {
        val page = pages[uri.toString()]
        val to = onward[uri.toString()]
        return when {
            to != null -> MockClientHttpResponse(ByteArray(0), HttpStatus.FOUND).apply { headers.location = URI(to) }
            page == null -> MockClientHttpResponse(ByteArray(0), HttpStatus.NOT_FOUND)
            else -> page()
        }
    }

    /** A request the site does not answer: its connection refused as it is sent. */
    private class UnansweredRequest(uri: URI) : MockClientHttpRequest(HttpMethod.GET, uri) {
        override fun executeInternal(): ClientHttpResponse = throw ConnectException("Connection refused: $uri")
    }

    /** A request whose answer is chosen by the query its body holds, once it is sent. */
    private inner class QueryRequest(uri: URI) : MockClientHttpRequest(HttpMethod.POST, uri) {
        override fun executeInternal(): ClientHttpResponse {
            val sent = URLDecoder.decode(bodyAsString, Charsets.UTF_8)
            queried += sent
            val query = queries.firstOrNull { it.address == uri.toString() && it.holding in sent }
            // A query service answers in the format the query asks, in XML of none asked: as Wikidata's does
            val type = if (ASKED_JSON in sent) query?.type else ANSWERED_XML
            return if (query == null) MockClientHttpResponse(ByteArray(0), HttpStatus.NOT_FOUND)
            else MockClientHttpResponse(query.body, HttpStatus.OK).apply { headers.contentType = type }
        }
    }

    private companion object {
        /** What a query's body holds asking for its rows in JSON. */
        const val ASKED_JSON = "format=json"

        /** The rows of a query asked of no format, as Wikidata's query service answers them. */
        val ANSWERED_XML = MediaType("application", "sparql-results+xml")
    }
}
