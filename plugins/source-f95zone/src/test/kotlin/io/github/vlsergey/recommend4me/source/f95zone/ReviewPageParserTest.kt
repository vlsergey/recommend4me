package io.github.vlsergey.recommend4me.source.f95zone

import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewPageParserTest {

    @Test
    fun `reviews come with their id, author, stars, text and date, and the page count`() {
        val page = ReviewPageParser.parse(javaClass.getResource("/reviews/159108-page1.html")!!.readText())

        assertEquals(2, page.lastPage)
        assertEquals(listOf(371318L, 370001L), page.reviews.map { it.reviewId })
        val first = page.reviews[0]
        assertEquals("ReviewerOne", first.author)
        assertEquals(5.0, first.stars)
        assertEquals(OffsetDateTime.parse("2026-09-20T02:04:24+03:00"), first.postedAt)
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
    fun `a page without navigation is the only one`() {
        assertEquals(1, ReviewPageParser.parse("<html><body></body></html>").lastPage)
    }
}
