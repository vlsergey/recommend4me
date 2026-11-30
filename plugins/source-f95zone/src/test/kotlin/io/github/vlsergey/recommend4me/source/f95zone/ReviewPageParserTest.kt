package io.github.vlsergey.recommend4me.source.f95zone

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewPageParserTest {

    private fun page(name: String) =
        ReviewPageParser.parse(javaClass.getResource("/source-f95zone/pages/reviews/$name.html")!!.readText())

    @Test
    fun `reviews come with their id, author, stars, text and date, and the page count`() {
        val page = page("159108-page1")

        assertEquals(2, page.lastPage)
        // The highlight above the list quotes a review: it is none of the page's
        assertEquals(listOf(371318L, 370001L), page.reviews.map { it.reviewId })
        val first = page.reviews[0]
        assertEquals("ReviewerOne", first.author)
        assertEquals(5.0, first.stars)
        assertEquals(Instant.parse("2026-09-19T23:04:24Z"), first.postedAt?.toInstant())
        assertEquals(
            "Lorem ipsum dolor sit amet, consectetur adipiscing elit. " +
                "Sed do eiusmod tempor incididunt ut labore.\n\n" +
                "Ut enim ad minim veniam, quis nostrud exercitation.",
            first.content,
        )
        // A quote of someone else's post is not the reviewer's word
        assertEquals("Excepteur sint occaecat.\nCupidatat non proident, sunt in culpa.", page.reviews[1].content)
        assertEquals(2.0, page.reviews[1].stars)
    }

    @Test
    fun `a page of the reviews kept from before the site's reviews of 2026-11 reads as it did`() {
        val page = page("159108-before")

        assertEquals(2, page.lastPage)
        assertEquals(listOf(371318L, 370001L), page.reviews.map { it.reviewId })
        assertEquals("ReviewerOne", page.reviews[0].author)
        assertEquals(5.0, page.reviews[0].stars)
        assertEquals(Instant.parse("2026-09-19T23:04:24Z"), page.reviews[0].postedAt?.toInstant())
        assertEquals("Excepteur sint occaecat.\nCupidatat non proident, sunt in culpa.", page.reviews[1].content)
    }

    @Test
    fun `a page without navigation is the only one`() {
        assertEquals(1, ReviewPageParser.parse("<html><body></body></html>").lastPage)
    }
}
