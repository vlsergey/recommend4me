package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.picture.HostedPictures
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.springframework.http.MediaType

/**
 * The marks of a site's item's review and picture as its card shows them: marked +1 or -1, taken back; a mark of
 * another number refused, of no such review or picture refused as not found.
 */
class ItemMarkSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val sites: FakeSites,
    private val captures: CaptureController,
    private val items: ItemsController,
    private val marks: MarksController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun card(source: String, work: String) = items.getItem(source, idOf(source, work)).body!!

    /** The page of the work of its review and its picture of the colour [rgb] (hex) the host of the pictures gives. */
    @Given("the site {string} has the work {string} of the review {string} and the picture of the colour {string}")
    fun work(source: String, work: String, review: String, rgb: String) {
        val colour = rgb.toInt(HEX)
        val name = HostedPictures.pictureOf(colour)
        sites.answers("${HostedPictures.BASE}/$name", HostedPictures.picture(colour), MediaType.IMAGE_PNG)
        siteWorks.send(
            source,
            mapOf(
                "work" to work,
                "title" to "Storm",
                "tags" to "storm",
                "annotation" to "A storm at sea",
                "pictures" to name,
                "review" to review,
            ),
        )
    }

    @When("the user marks the picture {int} of the work {string} of {string} as one to pass the work by")
    fun passedBy(position: Int, work: String, source: String) =
        assertEquals(204, marks.markPicture(source, idOf(source, work), position, Mark(-1)).statusCode.value())

    @Then("the review of the work {string} of {string} shows the mark {int}")
    fun reviewMarked(work: String, source: String, mark: Int) =
        assertEquals(mark, card(source, work).reviews.single().mark)

    @Then("the review of the work {string} of {string} shows no mark")
    fun reviewUnmarked(work: String, source: String) = assertNull(card(source, work).reviews.single().mark)

    @Then("the picture of the work {string} of {string} shows the mark {int}")
    fun pictureMarked(work: String, source: String, mark: Int) =
        assertEquals(mark, card(source, work).pictures.single().mark)

    @Then("the picture of the work {string} of {string} shows no mark")
    fun pictureUnmarked(work: String, source: String) = assertNull(card(source, work).pictures.single().mark)

    @Then("marking the review {string} of the work {string} of {string} is refused: no such review")
    fun noReview(review: String, work: String, source: String) =
        assertNotFound(Refusal.NO_SUCH_REVIEW) { marks.markReview(source, idOf(source, work), review, Mark(1)) }

    @Then("marking the review {string} of the work {string} of {string} {int} is refused")
    fun badMark(review: String, work: String, source: String, mark: Int) {
        assertFailsWith<Refused> { marks.markReview(source, idOf(source, work), review, Mark(mark)) }
    }

    @Then("marking the picture {int} of the work {string} of {string} is refused: no such picture")
    fun noPicture(position: Int, work: String, source: String) =
        assertNotFound(Refusal.NO_SUCH_PICTURE) { marks.markPicture(source, idOf(source, work), position, Mark(1)) }

    private companion object {
        const val HEX = 16
    }
}
