package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.contenttype.StandardTags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.jsoup.Jsoup
import org.springframework.web.client.RestClient

/** The extension finds on the site's pages what the application knows of them. */
class F95ZoneDecorTest {

    private val source = F95Zone(RestClient.create())
    private val decor = source.pageDecor

    private fun page(name: String) = javaClass.getResource(name)!!.readText()

    @Test
    fun `the addresses of a thread name its game`() {
        assertEquals("210009", source.siteIdOf("https://f95zone.to/threads/some-game-v0-5-dev.210009/"))
        assertEquals("210009", source.siteIdOf("https://f95zone.to/threads/some-game.210009/reviews/?sort=newest"))
        assertEquals("210009", source.siteIdOf("https://f95zone.to/threads/210009/br-reviews/page-2"))
        assertEquals("210009", source.siteIdOf("https://f95zone.to/threads/some-game.210009/post-123#post-123"))
        assertNull(source.siteIdOf("https://f95zone.to/sam/latest_alpha/"))
        assertNull(source.siteIdOf("https://elsewhere.example/threads/x.210009/"))
    }

    @Test
    fun `the work's tags go after the site's own, which hold every tag the parser reads`() {
        val html = page("/source-f95zone/pages/threads/210009.html")
        val after = decor.facets.single { it.facet == StandardTags.TAGS.key }.after!!
        val block = Jsoup.parse(html).select(after)
        assertEquals(1, block.size)
        assertEquals(
            ThreadPageParser.parse(html).tags.map { it.lowercase() },
            block.select("a.tagItem").map { it.text().trim().lowercase() },
        )
    }

    @Test
    fun `the reviews of a page are the ones the parser reads`() {
        val html = page("/source-f95zone/pages/reviews/159108-page1.html")
        val r = decor.reviews!!
        val ids = Jsoup.parse(html).select(r.selector).map { it.attr(r.idAttribute).removePrefix(r.idPrefix) }
        assertEquals(ReviewPageParser.parse(html).reviews.map { it.reviewId.toString() }, ids)
    }

    @Test
    fun `a developer's games are found by their name, a tag has no page of its own`() {
        assertEquals(
            "https://f95zone.to/sam/latest_alpha/#/cat=games/page=1/creator=Big%20Studio",
            source.valueUrl(F95Zone.DEVELOPER, "1", "Big Studio"),
        )
        assertNull(source.valueUrl(F95Zone.TAG, "130", "sandbox"))
    }

    @Test fun `a game's thread names the game`() = assertEquals("317174", source.siteIdOf(source.itemUrl("317174")))
}
