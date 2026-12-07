package io.github.vlsergey.recommend4me.scenario.picture

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.status.StatusController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The pictures of the works, from the site to the model: downloaded and analysed — the status telling how far, as the
 * analysis tells it —; the user marks a picture of a graded work "I would pick the work for this", and takes the mark
 * back.
 */
class PictureMarkSteps(
    private val stores: Stores,
    private val marks: MarksController,
    private val status: StatusController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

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
}
