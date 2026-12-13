package io.github.vlsergey.recommend4me.scenario.review

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.api.model.MatchFeedbackRequest
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A review or a picture marked, learnt by the model: the user says of a review or a picture of a graded work "I would
 * pick the work for this"; the model learns of it, and a work of a review or a picture alike shows the match, a work of
 * others none; the user's word on a match — "alike", "unlike" — kept and shown with it. A site's page gives a work one
 * review, its first.
 */
class ReviewMarkSteps(
    private val stores: Stores,
    private val marks: MarksController,
    private val items: ItemsController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @When("the user marks the review of the work {string} of {string} as one to pick the work for")
    fun marked(work: String, source: String) =
        assertEquals(204, marks.markReview(source, idOf(source, work), REVIEW, Mark(1)).statusCode.value())

    @When("the user takes back the mark of the review of the work {string} of {string}")
    fun unmarked(work: String, source: String) {
        marks.unmarkReview(source, idOf(source, work), REVIEW)
    }

    /** A match of a work's review or picture with one marked: what is matched, what was marked, the user's word. */
    private data class Match(val kind: MatchFeedbackRequest.Kind, val ref: String, val marked: String, val shown: Shown)

    /** What the screen shows of a match: the mark the user gave, the content marked, the user's word on the match. */
    private data class Shown(val mark: Int, val content: String?, val verdict: Int?)

    /** The matches of the work's reviews or pictures ([kind], "review" or "picture") with those marked of [marked]. */
    private fun matches(work: String, source: String, kind: String, marked: String): List<Match> {
        val screen = items.getItemPrediction(source, idOf(source, work)).body!!
        val of = idOf(source, marked)
        return when (kind.removeSuffix("s")) {
            "review" ->
                screen.reviewMatches
                    .filter { it.markItem == of }
                    .map {
                        Match(REVIEWS, it.reviewId, it.markReviewId, Shown(it.mark, it.markContent, it.verdict))
                    }
            "picture" ->
                screen.pictureMatches
                    .filter { it.markItem == of }
                    .map {
                        Match(PICTURES, "${it.position}", "${it.markPosition}", Shown(it.mark, null, it.verdict))
                    }
            else -> error("no matches of $kind: of reviews or pictures")
        }
    }

    /**
     * The work's reviews or pictures alike those marked of the work [marked], a row a match, every one the user marked
     * to pick the work for: the content marked "beginning" so, the user's word "said" on it — "alike", "unlike",
     * "nothing". A table of no row: none alike.
     */
    @Then("the work {string} of {string} shows its {word} alike those marked of {string}:")
    fun alike(work: String, source: String, kind: String, marked: String, rows: DataTable) {
        val matches = matches(work, source, kind, marked)
        val expected = rows.asMaps()
        assertEquals(expected.size, matches.size, "$matches")
        expected.zip(matches).forEach { (row, match) ->
            assertEquals(1, match.shown.mark, "$match")
            row["beginning"]?.let { assertTrue(match.shown.content.orEmpty().startsWith(it), "$match") }
            row["said"]?.let { assertEquals(it, WORDS.entries.single { w -> w.value == match.shown.verdict }.key) }
        }
    }

    /** The user's word on the work's one match with what was marked of the work [marked]: "alike" or "unlike". */
    @When("the user says the {word} of the work {string} of {string} is {word} the one marked of {string}")
    fun said(kind: String, work: String, source: String, word: String, marked: String) {
        val match = matches(work, source, kind, marked).single()
        val feedback =
            MatchFeedbackRequest(
                kind = match.kind,
                markSource = source,
                markItem = idOf(source, marked),
                markRef = match.marked,
                matchSource = source,
                matchItem = idOf(source, work),
                matchRef = match.ref,
                verdict = WORDS.getValue(word)!!,
            )
        assertEquals(204, marks.giveMatchFeedback(feedback).statusCode.value())
    }

    private companion object {
        /** The review a site's page of the tests gives a work: its first. */
        const val REVIEW = "r1"

        val REVIEWS = MatchFeedbackRequest.Kind.REVIEW
        val PICTURES = MatchFeedbackRequest.Kind.PICTURE

        /** The user's words on a match. */
        val WORDS = mapOf("alike" to 1, "unlike" to -1, "nothing" to null)
    }
}
