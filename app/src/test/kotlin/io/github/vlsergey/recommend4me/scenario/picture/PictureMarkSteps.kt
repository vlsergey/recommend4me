package io.github.vlsergey.recommend4me.scenario.picture

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.api.model.MatchFeedbackRequest
import io.github.vlsergey.recommend4me.api.model.PictureMatch
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.status.StatusController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.http.MediaType

/**
 * The pictures of the works, from the site to the model: a site's page lists a work's picture, the host of the pictures
 * giving each of a colour of its own; downloaded and analysed — the status telling how far, as the analysis tells it —;
 * the user marks a picture of a graded work "I would pick the work for this", the model learns of it, a work of a
 * picture alike shows the match and one of other pictures none; a match said "not that" no longer offered.
 */
class PictureMarkSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val sites: FakeSites,
    private val captures: CaptureController,
    private val grades: GradesController,
    private val marks: MarksController,
    private val items: ItemsController,
    private val status: StatusController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The page of the work sent, of the [tags], its picture one of the colour [rgb] the host of the pictures gives. */
    private fun sent(source: String, work: String, title: String, tags: String, rgb: Int) {
        val name = HostedPictures.pictureOf(rgb)
        sites.answers("${HostedPictures.BASE}/$name", HostedPictures.picture(rgb), MediaType.IMAGE_PNG)
        siteWorks.send(
            source,
            mapOf("work" to work, "title" to title, "tags" to tags, "annotation" to "A tale", "pictures" to name),
        )
    }

    @Given(
        "the site {string} has the work {string} titled {string} of the tags {string}, its picture of the colour " +
            "{string}"
    )
    fun work(source: String, work: String, title: String, tags: String, rgb: String) =
        sent(source, work, title, tags, rgb.toInt(HEX))

    /**
     * [count] works named [prefix] and their number, by turns of the land graded 1 and of the sea graded 5, each of a
     * picture of a colour of its own but the work [marked], of the colour [rgb].
     */
    @Given(
        "the site {string} has {int} works {string}, by turns of the land graded 1 and of the sea graded 5, " +
            "each of a picture of a colour of its own but {string} of the colour {string}"
    )
    fun graded(source: String, count: Int, prefix: String, marked: String, rgb: String) =
        (1..count).forEach { k ->
            val sea = k % 2 == 0
            val colour = if ("$prefix$k" == marked) rgb.toInt(HEX) else OTHERS[k % OTHERS.size]
            sent(source, "$prefix$k", "Voyage $k", if (sea) "sea" else "land", colour)
            grades.rateItem(source, idOf(source, "$prefix$k"), RatingRequest(if (sea) SEA else LAND))
        }

    /** The catalogue the strength of a likeness is measured among: a picture alike is a surprise among many. */
    @Given("the site {string} has {int} works {string} more, each of a picture of a colour of its own")
    fun catalogue(source: String, count: Int, prefix: String) =
        (1..count).forEach { k -> sent(source, "$prefix$k", "Other $k", "land", OTHERS[k % OTHERS.size] + k) }

    /** Downloaded and analysed, as the analysis told it: none left waiting. */
    @Then("the status tells {int} pictures analysed at least, none left waiting")
    fun analysed(least: Int) {
        val pictures = status.getStatus().body!!.work.single { it.name == "pictures" }
        assertTrue(pictures.done >= least, "analysed ${pictures.done} of ${pictures.total}")
        assertEquals(pictures.done + (pictures.failed ?: 0), pictures.total)
    }

    @When("the user marks the picture {int} of the work {string} of {string} as one to pick the work for")
    fun marked(position: Int, work: String, source: String) =
        assertEquals(204, marks.markPicture(source, idOf(source, work), position, Mark(1)).statusCode.value())

    @When("the user takes back the mark of the picture {int} of the work {string} of {string}")
    fun unmarked(position: Int, work: String, source: String) {
        marks.unmarkPicture(source, idOf(source, work), position)
    }

    /** The matches of the work's pictures with a picture marked of the work [marked]. */
    private fun matches(work: String, source: String, marked: String): List<PictureMatch> =
        items.getItem(source, idOf(source, work)).body!!.pictureMatches.filter {
            it.markItem == idOf(source, marked)
        }

    @Then("the work {string} of {string} shows its picture alike the picture marked of {string}")
    fun matched(work: String, source: String, marked: String) {
        val match = assertNotNull(matches(work, source, marked).singleOrNull(), "a match of the picture of $marked")
        assertEquals(1, match.mark)
    }

    @Then("the work {string} of {string} shows no picture alike the picture marked of {string}")
    fun notMatched(work: String, source: String, marked: String) =
        assertEquals(emptyList(), matches(work, source, marked))

    @When("the user says the picture of the work {string} of {string} is not alike the picture marked of {string}")
    fun notThat(work: String, source: String, marked: String) {
        val match = matches(work, source, marked).single()
        val feedback =
            MatchFeedbackRequest(
                kind = MatchFeedbackRequest.Kind.PICTURE,
                markSource = source,
                markItem = idOf(source, marked),
                markRef = match.markPosition.toString(),
                matchSource = source,
                matchItem = idOf(source, work),
                matchRef = match.position.toString(),
                verdict = -1,
            )
        assertEquals(204, marks.giveMatchFeedback(feedback).statusCode.value())
    }

    @Then("the work {string} of {string} no longer offers its picture as alike the picture marked of {string}")
    fun noLongerOffered(work: String, source: String, marked: String) =
        assertTrue(matches(work, source, marked).none { it.verdict != -1 }, "${matches(work, source, marked)}")

    private companion object {
        const val HEX = 16
        const val SEA = 5
        const val LAND = 1
        val OTHERS = listOf(0xC03020, 0x20C0B0, 0xB0B020, 0x9030C0, 0xE08040, 0x30E070, 0x7070F0, 0xF070B0, 0x606060)
    }
}
