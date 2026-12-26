package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.ParsedPage
import io.github.vlsergey.recommend4me.source.SourceContext
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.h2.tools.RunScript
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.client.ClientHttpResponse
import org.springframework.web.client.RestClient

/**
 * What a thread page writes of a game — and what a page that is not the game's writes: nothing. The plugin's own tables
 * in a database of memory, the application's in a memory context.
 */
class F95GamesTest {

    private val connection: Connection =
        DriverManager.getConnection("jdbc:h2:mem:f95-${System.nanoTime()};DB_CLOSE_DELAY=-1").also { c ->
            // The plugin's own tables as its migrations leave them; of the application's, the head of an item alone
            c.createStatement().use {
                it.execute(
                    "CREATE TABLE item(internal_id BIGINT PRIMARY KEY, site_id VARCHAR, " +
                        "version VARCHAR, updated_at TIMESTAMP)"
                )
                it.execute(
                    "CREATE TABLE item_availability(item_id BIGINT PRIMARY KEY, reason VARCHAR, checked_at TIMESTAMP)"
                )
            }
            listOf("V1__init.sql", "V4__threads_by_the_numbers_of_the_games.sql").forEach { name ->
                javaClass.getResourceAsStream("/db/f95zone/$name")!!.reader().use { RunScript.execute(c, it) }
            }
        }
    private val dsl: DSLContext = DSL.using(connection, SQLDialect.H2)
    private val memory = MemorySourceContext()
    private val context: SourceContext =
        object : SourceContext by memory {
            override val database: DSLContext
                get() = dsl
        }
    private val threads = F95Threads(dsl)
    private val games = F95Games(context, threads)
    private val now = Instant.parse("2026-10-14T10:00:00Z")

    @AfterTest fun close() = connection.close()

    private fun page(name: String) = javaClass.getResource("/source-f95zone/pages/threads/$name.html")!!.readText()

    /** A page answered with 200 that is not the thread: an error, a login page, a guard's interstitial. */
    private val notTheThread =
        "<html><body><h1 class=\"p-title-value\">Sit Amet [v1.0]</h1><div class=\"blockMessage\">Oops! We ran into some problems.</div></body></html>"

    /** The game of the thread 317174, written: its number. */
    private fun game() =
        memory.items.upsert(ItemHead("317174", "https://f95zone.to/threads/317174/", "Sit Amet", "v1.0"), now).id

    @Test
    fun `a capture returns the written items and the facts the saved page can supply again`() {
        val source = F95Zone(RestClient.create())
        val game = game()
        val thread = CapturedPage(F95Client.threadUrl(317174), page("317174"), now)
        val dictionary =
            CapturedPage(
                "https://f95zone.to/sam/latest_alpha/",
                javaClass.getResource("/source-f95zone/pages/latest-alpha.html")!!.readText(),
                now,
            )
        val reviews =
            CapturedPage(
                "https://f95zone.to/threads/159108/reviews/?sort=newest",
                javaClass.getResource("/source-f95zone/pages/reviews/159108-page1.html")!!.readText(),
                now,
            )
        // Real reviews wait for the game without an empty result that would discard the capture.
        assertFailsWith<PageNotReady> { source.captureWithKeys(reviews, context) }
        val reviewed = memory.items.upsert(ItemHead("159108", F95Client.threadUrl(159108), "Lorem Ipsum", "v0.97"), now)
        for ((page, items) in
            listOf(thread to listOf(game), dictionary to emptyList(), reviews to listOf(reviewed.id))) {
            val parsed = source.captureWithKeys(page, context)
            assertEquals(items, parsed.items)
            assertTrue(parsed.keys.isNotEmpty())
            assertEquals(source.pageKeys(page), parsed.keys)
        }
        assertEquals(setOf("371318", "370001"), memory.items.reviewIds(reviewed.id))
        val reply = CapturedPage(thread.url + "post-1", thread.html, now)
        assertEquals(ParsedPage(listOf(game)), source.captureWithKeys(reply, context))
    }

    @Test
    fun `an automatic download saves only the keys of the compact copy`() {
        val url = F95Client.threadUrl(210009)
        val id = memory.items.upsert(ItemHead("210009", url, "Lorem Ipsum", ""), now).id
        val body = page("210009")
        val http =
            RestClient.builder()
                .requestInterceptor { request, _, _ ->
                    assertEquals(url, request.uri.toString())
                    object : ClientHttpResponse {
                        override fun getStatusCode() = HttpStatus.OK

                        override fun getStatusText() = "OK"

                        override fun getHeaders() = HttpHeaders()

                        override fun getBody() = body.byteInputStream()

                        override fun close() = Unit
                    }
                }
                .build()
        val source = F95Zone(http)
        var saved = false
        val recording =
            object : SourceContext by context {
                override fun keepPage(page: CapturedPage, itemId: Long?, keys: List<String>) {
                    assertEquals(url, page.url)
                    assertEquals(id, itemId)
                    assertEquals(ThreadPageParser.parse(body).compactHtml, page.html)
                    assertTrue(keys.isNotEmpty())
                    assertEquals(source.pageKeys(page), keys)
                    saved = true
                }
            }
        assertTrue(source.pageDownload.refresh(id, recording))
        assertTrue(saved)
    }

    @Test
    fun `a browser challenge stops automatic retries at this version without marking the game missing`() {
        // https://f95zone.to/threads/32422/ on 2026-12-21: HTTP 403, Cf-Mitigated: challenge.
        // The thread was already recorded as refused at v0.10.3.
        val url = "https://f95zone.to/threads/32422/"
        val item = ItemHead("32422", url, "Wife Adventures - The Control App", "v0.10.3")
        val id = memory.items.upsert(item, now).id
        dsl.execute("INSERT INTO item(internal_id, site_id, version) VALUES (?, ?, ?)", id, item.siteId, item.version)
        val http =
            RestClient.builder()
                .requestInterceptor { request, _, _ ->
                    assertEquals(url, request.uri.toString())
                    object : ClientHttpResponse {
                        override fun getStatusCode() = HttpStatus.FORBIDDEN

                        override fun getStatusText() = "Forbidden"

                        override fun getHeaders() = HttpHeaders().apply { set("Cf-Mitigated", "challenge") }

                        // Only the title of the captured page, without Cloudflare's scripts and tokens.
                        override fun getBody() = "<title>Just a moment...</title>".byteInputStream()

                        override fun close() = Unit
                    }
                }
                .build()
        val source = F95Zone(http)
        assertEquals(listOf(id), threads.needingDetails(includeGuestPages = true))
        repeat(2) {
            val error = assertFailsWith<F95Exception> { source.pageDownload.refresh(id, context) }
            assertEquals(HttpStatus.FORBIDDEN.value(), error.status)
            assertTrue(threads.needingDetails(includeGuestPages = true).isEmpty())
            assertNull(memory.items.find(id)!!.unavailable)
        }
    }

    @Test
    fun `automatic thread and review selection skip missing pages until a successful visit`() {
        // Exercise the queries on the availability recorded for Ficbook 8468796. No HTTP response
        // from F95zone is assumed or simulated here.
        dsl.execute("INSERT INTO item(internal_id, site_id) VALUES (2, '8468796')")
        dsl.execute("INSERT INTO f95_thread(item_id, review_count) VALUES (2, 1)")
        dsl.execute("INSERT INTO item_availability VALUES (2, 'NOT_FOUND', CURRENT_TIMESTAMP)")
        val reviews = ReviewQueue(dsl)
        assertTrue(threads.needingDetails(includeGuestPages = true).isEmpty())
        assertTrue(reviews.pending(now).isEmpty())
        assertEquals(0, reviews.countPending())

        dsl.execute("UPDATE item_availability SET reason = NULL WHERE item_id = 2")
        assertEquals(listOf(2L), threads.needingDetails(includeGuestPages = false))
        assertEquals(2L, reviews.pending(now).single().itemId)
        assertEquals(1, reviews.countPending())
    }

    @Test
    fun `a page without the first post says nothing of the game`() {
        assertTrue(!ThreadPageParser.parse(notTheThread).hasFirstPost)
        assertTrue(ThreadPageParser.parse(page("317174")).hasFirstPost)
    }

    @Test
    fun `a page without the first post changes nothing and does not mark the game read`() {
        val id = game()
        games.fromThread(id, ThreadPageParser.parse(page("317174")), loggedIn = true, now, fresh = true)
        val texts = memory.texts.getValue("317174").toMap()
        val numbers = memory.numbers["317174"].orEmpty().toMap()
        assertTrue(texts.getValue(F95Zone.OVERVIEW).startsWith("Sit Amet lorem ipsum dolor sit amet"))
        assertEquals("v1.0", threads.state(id)!!.detailsVersion)

        // The game's new version, and a page of it that is not the thread
        memory.items.upsert(ItemHead("317174", "https://f95zone.to/threads/317174/", "Sit Amet", "v1.1"), now)
        games.fromThread(id, ThreadPageParser.parse(notTheThread), loggedIn = true, now, fresh = true)
        assertEquals(texts, memory.texts.getValue("317174").toMap())
        assertEquals(numbers, memory.numbers["317174"].orEmpty().toMap())
        assertEquals("v1.0", threads.state(id)!!.detailsVersion, "the new version still to be read")
    }

    @Test
    fun `a number the header does not show is not taken away`() {
        val id = game()
        memory.items.setNumbers(id, mapOf(F95Zone.THREAD_RATING to 4.5, F95Zone.VOTES to 33.0))
        // A kept copy of an old parser: its header's rating is not read
        val page = ThreadPageParser.parse(page("317174")).copy(ratingAverage = null, ratingCount = null)
        games.fromThread(id, page, loggedIn = true, now, fresh = false)
        assertEquals(4.5, memory.numbers.getValue("317174")[F95Zone.THREAD_RATING])
        assertEquals(33.0, memory.numbers.getValue("317174")[F95Zone.VOTES])
    }

    @Test
    fun `a captured page that is not the thread, or a later page of it, writes nothing`() {
        val source = F95Zone(RestClient.create())
        val id = game()
        source.capture(CapturedPage("https://f95zone.to/threads/sit-amet.317174/", page("317174"), now), context)
        val texts = memory.texts.getValue("317174").toMap()

        assertEquals(
            emptyList(),
            source.capture(CapturedPage("https://f95zone.to/threads/sit-amet.317174/", notTheThread, now), context),
        )
        // A later page: the first post on it is another's
        assertEquals(
            emptyList(),
            source.capture(
                CapturedPage("https://f95zone.to/threads/sit-amet.317174/page-7", page("210009"), now),
                context,
            ),
        )
        assertEquals(texts, memory.texts.getValue("317174").toMap())
        // The first page is the thread itself
        assertEquals(
            listOf(id),
            source.capture(
                CapturedPage("https://f95zone.to/threads/sit-amet.317174/page-1", page("317174"), now),
                context,
            ),
        )
        // A game never seen, of a page that is not the thread: not made
        assertEquals(
            emptyList(),
            source.capture(CapturedPage("https://f95zone.to/threads/other.999/", notTheThread, now), context),
        )
        assertNull(memory.items.idOf("999"))
    }

    @Test
    fun `a page of a game's reviews the browser sends writes them, of the site's address of now and of before`() {
        val source = F95Zone(RestClient.create())
        val id = memory.items.upsert(ItemHead("159108", F95Client.threadUrl(159108), "Lorem Ipsum", "v0.97"), now).id
        val reviews = javaClass.getResource("/source-f95zone/pages/reviews/159108-page1.html")!!.readText()
        assertEquals(
            listOf(id),
            source.capture(
                CapturedPage("https://f95zone.to/threads/lorem-ipsum.159108/reviews/?sort=newest", reviews, now),
                context,
            ),
        )
        assertEquals(setOf("371318", "370001"), memory.items.reviewIds(id))
        val before = javaClass.getResource("/source-f95zone/pages/reviews/159108-before.html")!!.readText()
        assertEquals(
            listOf(id),
            source.capture(
                CapturedPage("https://f95zone.to/threads/lorem-ipsum.159108/br-reviews/", before, now),
                context,
            ),
        )
    }
}
