package io.github.vlsergey.recommend4me.scenario.review

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.api.model.MatchFeedbackRequest
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.api.model.ReviewMatch
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A review marked, learnt by the model: the user says of a review of a graded work "I would pick the work for this";
 * the model learns of it, and a work of a review alike shows the match, a work of other reviews none; the user's word
 * on a match — "that one", "not that" — kept and shown with it. A site's page gives a work one review, its first.
 */
class ReviewMarkSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val grades: GradesController,
    private val marks: MarksController,
    private val items: ItemsController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun sent(source: String, work: String, title: String, tags: String, review: String) {
        siteWorks.send(
            source,
            mapOf("work" to work, "title" to title, "tags" to tags, "annotation" to "A tale", "review" to review),
        )
    }

    @Given("the site {string} has the work {string} titled {string} of the tags {string}, its review {string}")
    fun work(source: String, work: String, title: String, tags: String, review: String) =
        sent(source, work, title, tags, review)

    /**
     * [count] works named [prefix] and their number, by turns of the land graded 1 and of the sea graded 5, each of a
     * review of words of its own but the work [marked], of the review [review].
     */
    @Given(
        "the site {string} has {int} works {string}, by turns of the land graded 1 and of the sea graded 5, " +
            "each of a review of its own but {string} of the review {string}"
    )
    fun graded(source: String, count: Int, prefix: String, marked: String, review: String) =
        (1..count).forEach { k ->
            val sea = k % 2 == 0
            val text = if ("$prefix$k" == marked) review else "${WORDS[k]} ${WORDS[k + count]} ${WORDS[k + 2 * count]}"
            sent(source, "$prefix$k", "Voyage $k", if (sea) "sea" else "land", text)
            grades.rateItem(source, idOf(source, "$prefix$k"), RatingRequest(if (sea) SEA else LAND))
        }

    /** The catalogue the strength of a likeness is measured among: a review alike is a surprise among many. */
    @Given("the site {string} has {int} works {string} more, each of a review of its own")
    fun catalogue(source: String, count: Int, prefix: String) =
        (1..count).forEach { k -> sent(source, "$prefix$k", "Other $k", "land", "${WORDS[k % WORDS.size]} other $k") }

    @When("the user marks the review of the work {string} of {string} as one to pick the work for")
    fun marked(work: String, source: String) =
        assertEquals(204, marks.markReview(source, idOf(source, work), REVIEW, Mark(1)).statusCode.value())

    @When("the user takes back the mark of the review of the work {string} of {string}")
    fun unmarked(work: String, source: String) {
        marks.unmarkReview(source, idOf(source, work), REVIEW)
    }

    /** The matches of the work's reviews with the review marked of the work [marked]. */
    private fun matches(work: String, source: String, marked: String): List<ReviewMatch> =
        items.getItem(source, idOf(source, work)).body!!.reviewMatches.filter { it.markItem == idOf(source, marked) }

    @Then("the work {string} of {string} shows its review alike the review marked of {string}, beginning {string}")
    fun matched(work: String, source: String, marked: String, beginning: String) {
        val match = assertNotNull(matches(work, source, marked).singleOrNull(), "a match of the review of $marked")
        assertEquals(1, match.mark)
        assertTrue(match.markContent.startsWith(beginning), match.markContent)
    }

    @Then("the work {string} of {string} shows no review alike the review marked of {string}")
    fun notMatched(work: String, source: String, marked: String) =
        assertEquals(emptyList(), matches(work, source, marked))

    /** The user's word on the match: "that one" (1) or "not that" (-1). */
    @When("the user says the review of the work {string} of {string} is {word} the review marked of {string}")
    fun said(work: String, source: String, word: String, marked: String) {
        val match = matches(work, source, marked).single()
        val feedback =
            MatchFeedbackRequest(
                kind = MatchFeedbackRequest.Kind.REVIEW,
                markSource = source,
                markItem = idOf(source, marked),
                markRef = match.markReviewId,
                matchSource = source,
                matchItem = idOf(source, work),
                matchRef = match.reviewId,
                verdict = VERDICTS.getValue(word),
            )
        assertEquals(204, marks.giveMatchFeedback(feedback).statusCode.value())
    }

    @Then("the work {string} of {string} shows its review alike the review marked of {string}, said so")
    fun saidAlike(work: String, source: String, marked: String) =
        assertEquals(1, matches(work, source, marked).single().verdict)

    @Then("the work {string} of {string} no longer offers its review as alike the review marked of {string}")
    fun noLongerOffered(work: String, source: String, marked: String) =
        assertTrue(matches(work, source, marked).none { it.verdict != -1 }, "${matches(work, source, marked)}")

    private companion object {
        /** The review a site's page of the tests gives a work: its first. */
        const val REVIEW = "r1"
        const val SEA = 5
        const val LAND = 1

        /** The user's words on a match. */
        val VERDICTS = mapOf("alike" to 1, "unlike" to -1)

        val WORDS =
            ("apple bridge candle desert engine forest garden hammer island jungle kettle ladder mirror needle " +
                    "orchard pencil quarry ribbon saddle tunnel valley window yarrow zipper anchor basket cobble")
                .split(' ')
    }
}
