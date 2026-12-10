package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.wikidata.ItemsApi
import io.github.vlsergey.recommend4me.api.wikidata.QueryApi
import io.github.vlsergey.recommend4me.api.wikidata.model.Entity
import io.github.vlsergey.recommend4me.api.wikidata.model.Term
import io.github.vlsergey.recommend4me.api.wikidata.model.Text
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpRequest
import org.springframework.http.HttpStatusCode
import org.springframework.http.client.ClientHttpRequestExecution
import org.springframework.http.client.ClientHttpResponse
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.support.RestClientAdapter
import org.springframework.web.service.invoker.HttpServiceProxyFactory

/**
 * The requests of the catalogue to Wikidata — to its API and to its query service — by the client generated of their
 * description (`api/wikidata.yaml`), sent again when Wikidata asks to wait; and the statements of entries, as the query
 * service answers them. Asked by the client of the sites the application gives its plugins (SiteClient): in the tests,
 * the answers a scenario saved.
 */
internal class WikidataClient(http: RestClient) {
    private val items: ItemsApi = proxy(http, API)
    private val query: QueryApi = proxy(http.mutate().requestInterceptor(::whole).build(), QUERY)

    /** The items the API's search by names and aliases finds of [text] in the language [lang], [limit] at most. */
    fun searched(text: String, lang: String, limit: Int): List<String> = asked {
        items.api(ACTION_SEARCH, JSON, ITEM, limit, lang, lang, text, null, null, null, null, null, null, null)
    }
        .search
        .orEmpty()
        .mapNotNull { it.id }

    /** The titles of the pages the search by their whole text finds of [text] — an item's page by its id. */
    fun searchedInText(text: String, limit: Int): List<String> = asked {
        items.api(ACTION_QUERY, JSON, null, null, null, null, null, null, null, null, SEARCH, 0, limit, text)
    }
        .query
        ?.search
        .orEmpty()
        .mapNotNull { it.title }

    /** The items [ids], fifty at most, with what [props] asks of them, in [languages] when given; by their ids. */
    fun entities(ids: List<String>, props: List<String>, languages: List<String>?): Map<String, Entity> = asked {
        items.api(
            ACTION_ENTITIES,
            JSON,
            null,
            null,
            null,
            null,
            null,
            props.joinToString("|"),
            ids.joinToString("|"),
            languages?.joinToString("|"),
            null,
            null,
            null,
            null,
        )
    }
        .entities
        .orEmpty()

    /**
     * The rows a query of the query service answers; sent in the body, as a list of hundreds of items does not fit an
     * address.
     */
    fun sparql(query: String): List<Map<String, Term>> = asked {
        this.query.sparql(query, JSON)
    }
        .results
        ?.bindings
        .orEmpty()

    /**
     * The statements of [properties] of every entry [entries] binds to `?c` — a list of them, or a subquery selecting
     * them — asked by themselves as the classes are: entry to property to its values, an item by its id, any other
     * value as its text. A list is joined as it is: wrapped in a subquery of its own, thousands of entries take the
     * service most of a minute.
     */
    fun statements(entries: String, properties: Set<String>): Map<String, Map<String, List<String>>> {
        val asked = properties.filter { PROPERTY.matches(it) }.distinct()
        if (asked.isEmpty()) return emptyMap()
        val values = asked.joinToString(" ") { "wdt:$it" }
        val out = HashMap<String, MutableMap<String, MutableList<String>>>()
        sparql("SELECT ?c ?p ?v WHERE { $entries VALUES ?p { $values } ?c ?p ?v . }").forEach { row ->
            val character = idOf(row["c"])
            val property = idOf(row["p"])
            val v = row["v"]
            val value = v?.value.orEmpty()
            val shown = if (v?.type == "uri" && value.startsWith(ENTITY)) value.removePrefix(ENTITY) else value
            out.getOrPut(character) { HashMap() }.getOrPut(property) { ArrayList() } += shown
        }
        return out
    }

    /**
     * The parts of the item [id] — itself, and whatever is a part of it, in a series of it, a work of it or set in it
     * (P179, P361, P8345, P1434), any steps down —, walked once.
     */
    fun partsOf(id: String): List<String> =
        sparql("SELECT DISTINCT ?part WHERE { ?part (wdt:P179|wdt:P361|wdt:P8345|wdt:P1434)* wd:$id . }")
            .map { idOf(it["part"]) }
            .filter { ITEM_ID.matches(it) }

    /**
     * What [ask] answers. Asked too often, Wikidata answers 429 with how long to wait (Retry-After): it is asked again
     * after that, for as long as the waits add up to no more than [TIMEOUT]; an answer of 429 without the header, or
     * past it, fails as any other. A gateway's failure or the service busy (502, 503, 504) — frequent of its query
     * service — is asked again once (#32), after the wait it tells, else after [PAUSE].
     */
    private fun <T> asked(ask: () -> T): T {
        var waited = Duration.ZERO
        var again = SERVER_AGAIN
        while (true) {
            val wait =
                try {
                    return ask()
                } catch (e: HttpClientErrorException.TooManyRequests) {
                    e.responseHeaders?.getFirst("Retry-After")?.let(::retryAfter)?.takeIf { waited + it <= TIMEOUT }
                        ?: throw e
                } catch (e: HttpServerErrorException) {
                    if (e.statusCode.value() !in PASSING || again-- == 0) throw e
                    e.responseHeaders?.getFirst("Retry-After")?.let(::retryAfter) ?: PAUSE
                }
            Thread.sleep(wait.toMillis())
            waited += wait
        }
    }

    /**
     * The answer of the query service read whole, and told for what it is when it is no answer of rows. A query past
     * its minute is answered 200 and the rows it found so far, then the service's own stack of the timeout in place of
     * the rest: an answer of JSON that does not end as one fails telling how it ends — a timeout told as one, not as a
     * JSON the client could not read.
     */
    private fun whole(
        request: HttpRequest,
        body: ByteArray,
        execution: ClientHttpRequestExecution,
    ): ClientHttpResponse {
        val response = execution.execute(request, body)
        val read = response.use { it.body.readAllBytes() }
        val text = String(read, Charsets.UTF_8).trimEnd()
        if (response.statusCode.is2xxSuccessful && !text.endsWith("}"))
            throw RestClientException(
                "the query service answered ${response.statusCode.value()} with no whole answer, " +
                    "${read.size} bytes ending: ${text.takeLast(TOLD).replace(SPACES, " ")}"
            )
        return Read(response.statusCode, response.statusText, response.headers, read)
    }

    /** An answer read whole: its status, its headers, its body. */
    private class Read(
        private val status: HttpStatusCode,
        private val text: String,
        private val head: HttpHeaders,
        private val read: ByteArray,
    ) : ClientHttpResponse {
        override fun getStatusCode() = status

        override fun getStatusText() = text

        override fun getHeaders() = head

        override fun getBody() = read.inputStream()

        override fun close() = Unit
    }

    /** Retry-After as seconds, or as the date to retry at; null when it is neither. */
    private fun retryAfter(value: String): Duration? =
        value.trim().toLongOrNull()?.let { Duration.ofSeconds(it.coerceAtLeast(0)) }
            ?: runCatching {
                Duration.between(
                        Instant.now(),
                        ZonedDateTime.parse(value.trim(), DateTimeFormatter.RFC_1123_DATE_TIME),
                    )
                    .coerceAtLeast(Duration.ZERO)
            }
                .getOrNull()

    companion object {
        /** The Wikimedia user-agent policy: who asks, and where to find them. */
        private const val USER_AGENT = "recommend4me (https://github.com/vlsergey/recommend4me)"

        private const val API = "https://www.wikidata.org"
        private const val QUERY = "https://query.wikidata.org"

        private const val ACTION_SEARCH = "wbsearchentities"
        private const val ACTION_ENTITIES = "wbgetentities"
        private const val ACTION_QUERY = "query"
        private const val JSON = "json"
        private const val ITEM = "item"
        private const val SEARCH = "search"

        private val TIMEOUT: Duration = Duration.ofSeconds(60)

        /** A gateway's failure and the service busy, a timeout of a gateway: asked again. */
        private val PASSING = setOf(502, 503, 504)

        /** How many times a gateway's failure is asked again. */
        private const val SERVER_AGAIN = 1

        /** How much of the end of an answer of the query service that is no whole answer is told. */
        private const val TOLD = 300

        /** The spaces and the ends of lines of an answer told, each one space. */
        private val SPACES = Regex("\\s+")

        /** The wait before a gateway's failure is asked again, when it tells none. */
        private val PAUSE: Duration = Duration.ofSeconds(5)

        /** An item of Wikidata: "Q42". */
        private val ITEM_ID = Regex("Q\\d+")

        /** A property of Wikidata: "P8419". */
        private val PROPERTY = Regex("P\\d+")

        /** The address an item of Wikidata is given by in the answers of the query service. */
        private const val ENTITY = "http://www.wikidata.org/entity/"

        /** The id a value of the query service names: the last step of its address. */
        fun idOf(term: Term?): String = term?.value.orEmpty().substringAfterLast('/')

        /** The generated interface [T] asking [base] by the application's client [http], saying who asks. */
        private inline fun <reified T : Any> proxy(http: RestClient, base: String): T =
            HttpServiceProxyFactory.builderFor(
                    RestClientAdapter.create(
                        http.mutate().baseUrl(base).defaultHeader("User-Agent", USER_AGENT).build()
                    )
                )
                .build()
                .createClient(T::class.java)
    }
}

/**
 * Wikidata's language of a name good in every language ("mul", "default for all languages"): an item named in it alone
 * — "Ace Attorney" (Q339944) — is named so in every language that has no name of its own, as Wikidata shows it.
 */
internal const val EVERY_LANGUAGE = "mul"

/** The languages asked of Wikidata for the user's [languages]: they, and the one of every language. */
internal fun asked(languages: List<String>): List<String> = (languages + EVERY_LANGUAGE).distinct()

/** The texts of [languages] of these, of an item's labels or descriptions, by language; of every language else. */
@JvmName("textsInLanguages")
internal fun Map<String, Text>?.inLanguages(languages: List<String>): Map<String, String> =
    this.orEmpty().mapNotNull { (lang, text) -> text.value?.let { lang to it } }.toMap().inLanguages(languages)

/** The names of [languages] of these, by language; a language with none given the one of every language. */
internal fun Map<String, String>.inLanguages(languages: List<String>): Map<String, String> =
    languages.mapNotNull { lang -> (this[lang] ?: this[EVERY_LANGUAGE])?.let { lang to it } }.toMap()

/** The aliases of [languages] of these, by language: its own, then those of every language; none left out. */
internal fun Map<String, List<String>>.aliasesIn(languages: List<String>): Map<String, List<String>> =
    languages
        .associateWith { lang -> (this[lang].orEmpty() + this[EVERY_LANGUAGE].orEmpty()).distinct() }
        .filterValues { it.isNotEmpty() }
