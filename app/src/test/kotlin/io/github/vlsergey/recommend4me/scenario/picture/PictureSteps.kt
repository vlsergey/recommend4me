package io.github.vlsergey.recommend4me.scenario.picture

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.TwoSitesTestBase
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.PictureInfo
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.setvector.SetKind
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.http.MediaType

/**
 * The pictures of a work as a site's page lists them — its cover, then its screenshots —, the host of the pictures
 * giving each ([TwoSitesTestBase.pictureBase]) — or not answering at first —, and what the application made of them:
 * downloaded, analysed by the picture encoder of the tests, the sets of a work's screenshots.
 */
class PictureSteps(
    private val stores: Stores,
    private val sites: FakeSites,
    private val captures: CaptureController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The host of the pictures gives at [name] a picture of the colour [rgb] (hex), as a PNG. */
    @Given("the host of the pictures gives {string} of the colour {string}")
    fun coloured(name: String, rgb: String) =
        sites.answers("${TwoSitesTestBase.pictureBase}/$name", TwoSitesTestBase.picture(rgb.toInt(HEX)), PNG)

    /** The host of the pictures gives at [name] the picture kept as [saved] of the tests' resources. */
    @Given("the host of the pictures gives {string} saved as {string}")
    fun saved(name: String, saved: String) {
        val bytes = javaClass.getResource("/$saved")?.readBytes() ?: error("No picture saved as $saved")
        sites.answers("${TwoSitesTestBase.pictureBase}/$name", bytes, MediaType.parseMediaType("image/avif"))
    }

    /** The host of the pictures gives at [name] bytes that are no picture, as if a picture. */
    @Given("the host of the pictures gives {string} that is no picture")
    fun broken(name: String) =
        sites.answers("${TwoSitesTestBase.pictureBase}/$name", "no picture at all".toByteArray(), PNG)

    /** The host of the pictures answers not the first request of [name]: refused, as by a host down. */
    @Given("the host of the pictures does not answer {string} the first time")
    fun silentOnce(name: String) = sites.silentAt("${TwoSitesTestBase.pictureBase}/$name", 1)

    /**
     * The background runs till the pictures listed are downloaded, and no further: the application stopped before it
     * analysed them, the analysis planned left to its next start.
     */
    @When("the pictures listed are downloaded and the application stops before it analyses them")
    fun downloadedOnly() {
        do {
            val ran = assertNotNull(background.runFirst(), "the pictures were never downloaded")
        } while (ran != "pictures")
    }

    /** The page of the work [work] of [source] sent, listing the [pictures] (by commas) of the host of the pictures. */
    @When("the extension sends the page of the work {string} of {string} with the pictures {string}")
    fun sends(work: String, source: String, pictures: String) {
        val page = "$work|A tale of $work||A tale||".split('|').toMutableList().also { it[PICTURES] = pictures }
        val sent = captures.capturePage(CaptureRequest("https://$source.example/work/$work", page.joinToString("|")))
        assertEquals(200, sent.statusCode.value())
    }

    private fun picture(work: String, source: String, position: Int): PictureInfo {
        val pictures = items.getItem(source, idOf(source, work)).body!!.pictures
        return assertNotNull(pictures.singleOrNull { it.position == position }, "the picture $position of $pictures")
    }

    @Then("the picture {int} of the work {string} of {string} is analysed")
    fun analysed(position: Int, work: String, source: String) {
        val picture = picture(work, source, position)
        assertTrue(picture.analyzed && picture.error == null, "${picture.analyzed}: ${picture.error}")
    }

    /** The picture is not analysed yet, and nothing failed of it. */
    @Then("the picture {int} of the work {string} of {string} is not analysed yet")
    fun notYet(position: Int, work: String, source: String) {
        val picture = picture(work, source, position)
        assertTrue(!picture.analyzed && picture.error == null, "${picture.analyzed}: ${picture.error}")
    }

    /** The picture is not analysed, its error told as the application tells it. */
    @Then("the picture {int} of the work {string} of {string} is not analysed, told {string}")
    fun notAnalysed(position: Int, work: String, source: String, error: String) {
        val picture = picture(work, source, position)
        assertTrue(!picture.analyzed, "analysed")
        assertEquals(error, picture.error)
    }

    /** The work has a vector of the set of its screenshots, by the directions of the sets of its content type now. */
    @Then("the work {string} of {string} has the set of its screenshots")
    fun screenshots(work: String, source: String) {
        val store = stores.source(source)!!
        val id = idOf(source, work)
        val current = stores.typeOf(source).embeddings.ids()
        assertNotNull(store.setVectors.ofMany(listOf(id), current)[id]?.get(SetKind.SCREENS.key))
    }

    private companion object {
        /** The place of the pictures in a page of the sites of the tests ([TwoSitesTestBase]). */
        const val PICTURES = 4

        const val HEX = 16

        val PNG: MediaType = MediaType.IMAGE_PNG
    }
}
