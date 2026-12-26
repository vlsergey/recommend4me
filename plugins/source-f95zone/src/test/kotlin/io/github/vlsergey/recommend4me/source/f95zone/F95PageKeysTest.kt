package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.MemorySourceContext
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.springframework.web.client.RestClient

class F95PageKeysTest {
    private val source = F95Zone(RestClient.create())

    private fun html(file: String) = javaClass.getResource("/source-f95zone/pages/$file.html")!!.readText()

    private fun keys(path: String, body: String) =
        source.pageKeys(CapturedPage("https://f95zone.to/$path", body, Instant.EPOCH))

    @Test
    fun `a direct link to a reply on page 29 cannot supply the first post`() {
        val later = html("threads/reply-page")
        assertFalse(ThreadPageParser.parse(later).hasFirstPost)
        assertTrue(keys("threads/317174/", later).isEmpty())
    }

    @Test
    fun `a compact copy of a thread lacks the original's session and freshness`() {
        val body = html("threads/210009")
        val full = keys("threads/210009/", body)
        val compact = keys("threads/210009/", ThreadPageParser.parse(body).compactHtml)
        assertEquals(setOf("thread:210009"), full.map(source::pageKeyGroup).toSet())
        assertEquals(setOf("thread:210009|fresh", "thread:210009|member"), full.toSet() - compact.toSet())
        assertTrue(full.containsAll(compact))
        for (field in listOf("visible", "spoilers", "rating", "votes", "reviews", "overview", "latest", "notes")) {
            assertContains(compact, "thread:210009|$field")
        }
        assertContains(compact, "thread:210009|attribute:OS")
        assertContains(compact, "thread:210009|os:windows")
    }

    @Test
    fun `a hidden spoiler gives no key for a visible block and a later post says nothing about the game`() {
        val guest = keys("threads/29654/", html("threads/29654-guest"))
        assertContains(guest, "thread:29654|post")
        assertFalse("thread:29654|visible" in guest)
        assertFalse("thread:29654|member" in guest)
        assertFalse("thread:29654|changelog" in guest)
        val first = html("threads/317174")
        val member = keys("threads/317174/", first)
        assertContains(member, "thread:317174|prefixName:7")
        assertContains(member, "thread:317174|tag:point & click")
        assertFalse("thread:317174|rating" in member)
        assertEquals(member, keys("threads/317174/page-1", first))
        assertTrue(keys("threads/317174/page-2", first).isEmpty())
        assertTrue(keys("threads/317174/post-1", first).isEmpty())
        assertTrue(keys("threads/317174/", html("latest-alpha")).isEmpty())
    }

    @Test
    fun `a known game alone gives no information on an empty reviews page`() {
        val context = MemorySourceContext()
        val url = "https://f95zone.to/threads/159108/reviews/"
        context.items.upsert(ItemHead("159108", url, "Game"), Instant.EPOCH)
        val empty = CapturedPage(url, html("reviews/empty"), Instant.EPOCH)
        assertTrue(source.captureWithKeys(empty, context).empty)
    }

    @Test
    fun `review pages keep one group per review across the two layouts`() {
        val current = keys("threads/159108/reviews/?sort=newest", html("reviews/159108-page1"))
        val former = keys("threads/159108/br-reviews/", html("reviews/159108-before"))
        val groups = setOf("review:159108:371318", "review:159108:370001")
        assertEquals(groups, current.map(source::pageKeyGroup).toSet())
        assertEquals(groups, former.map(source::pageKeyGroup).toSet())
        for (field in listOf("text", "stars", "posted", "author")) {
            assertContains(current, "review:159108:371318|$field")
            assertContains(former, "review:159108:371318|$field")
        }
    }

    @Test
    fun `the dictionary keeps each tag and each prefix with its group`() {
        val dictionary = keys("sam/latest_alpha/", html("latest-alpha"))
        assertEquals(
            setOf("tag:2209", "tag:130", "prefix:7", "prefix:18"),
            dictionary.map(source::pageKeyGroup).toSet(),
        )
        assertContains(dictionary, "prefix:7|name")
        assertContains(dictionary, "prefix:7|group:engine")
        assertContains(dictionary, "prefix:18|group:status")
    }
}
