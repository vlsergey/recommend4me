package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.api.model.MatchFeedbackRequest
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.model.FeatureNames
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * A REVIEW MARKED, LEARNT BY THE MODEL: the user says of a review of a graded work "I would pick the work for this";
 * the model learns of it, and a work of a review alike shows the match, a work of other reviews none; the user's word
 * on a match — "not that" — is kept and shown with it.
 */
class ReviewMarksTest : TwoSitesTestBase() {

    @Test
    fun `a marked review is matched in a work of a review alike, and the user's word on the match is kept`() {
        // The marked work's review alone of the storm; the other works' each of words of its own. The likeness is made
        // as the reviews' vectors come — the sets of their works —, not before them of the marked one alone
        (1..8).forEach { k ->
            val sea = k % 2 == 0
            val review = if (k == 2) STORM else "${WORDS[k]} ${WORDS[k + 8]} ${WORDS[k + 16]}"
            alpha("rm$k|Voyage $k|${if (sea) "sea" else "land"}|A tale $k||$review")
            gradesController.rateItem("alpha", idOf("alpha", "rm$k"), RatingRequest(if (sea) 5 else 1))
        }
        // The catalogue the strength of a likeness is measured among: a review alike is a surprise among many
        (1..CATALOGUE).forEach { k -> alpha("rmf$k|Other $k|land|A tale||${WORDS[k % WORDS.size]} other $k") }
        alpha("rmx|Gale|sea|A tale of a gale||$STORM again")
        alpha("rmy|Barn|land|A tale of a barn||$FARM")
        val marked = idOf("alpha", "rm2")
        assertEquals(204, marksController.markReview("alpha", marked, "r1", Mark(1)).statusCode.value())
        model.trainModel("books")
        background.run()

        val gale = items.getItem("alpha", idOf("alpha", "rmx")).body!!
        val match = gale.reviewMatches.singleOrNull { it.markItem == marked }
        assertTrue(match != null, "the gale's review matched the marked one: ${gale.reviewMatches}")
        assertEquals(1, match.mark)
        assertTrue(match.markContent.startsWith(STORM), match.markContent)
        assertTrue(
            items.getItem("alpha", idOf("alpha", "rmy")).body!!.reviewMatches.none { it.markItem == marked },
            "the barn's review is not alike the storm",
        )

        // The worth of every part of the input measured, and the parts weighed, of the likeness of the reviews made
        // anew fold by fold: the reviews' part among them
        assertEquals(202, model.measurePartWorth("books").statusCode.value())
        assertEquals(202, model.measureWeighing("books", true).statusCode.value())
        background.run()
        val worth = model.getPartWorth("books").body!!
        assertTrue(worth.parts.any { it.part == FeatureNames.REVIEWS }, "the reviews' part: ${worth.parts}")
        assertEquals(200, model.getWeighing("books").statusCode.value())

        // "That one": the word kept, shown with the match
        fun feedback(verdict: Int) =
            MatchFeedbackRequest(
                kind = MatchFeedbackRequest.Kind.REVIEW,
                markSource = "alpha",
                markItem = marked,
                markRef = "r1",
                matchSource = "alpha",
                matchItem = idOf("alpha", "rmx"),
                matchRef = match.reviewId,
                verdict = verdict,
            )
        assertEquals(204, marksController.giveMatchFeedback(feedback(1)).statusCode.value())
        background.run()
        assertEquals(
            1,
            items.getItem("alpha", idOf("alpha", "rmx")).body!!.reviewMatches.single { it.markItem == marked }.verdict,
            "the match said alike shown with the word",
        )
        // "Not that": the word kept, the match no longer offered as one
        assertEquals(204, marksController.giveMatchFeedback(feedback(-1)).statusCode.value())
        background.run()
        assertTrue(
            items.getItem("alpha", idOf("alpha", "rmx")).body!!.reviewMatches.none {
                it.markItem == marked && it.verdict != -1
            },
            "a match said not alike is no longer offered as one",
        )

        marksController.unmarkReview("alpha", marked, "r1")
        (1..8).forEach { gradesController.unrateItem("alpha", idOf("alpha", "rm$it"), null) }
    }

    private companion object {
        const val STORM = "The storm at sea is wonderful and terrifying, waves over the deck"
        const val FARM = "A quiet farm with fields of wheat and a sleepy barn"
        const val CATALOGUE = 30
        val WORDS =
            ("apple bridge candle desert engine forest garden hammer island jungle kettle ladder mirror needle " +
                    "orchard pencil quarry ribbon saddle tunnel valley window yarrow zipper anchor basket cobble")
                .split(' ')
    }
}
