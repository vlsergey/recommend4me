package io.github.vlsergey.recommend4me.scenario.picture

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.core.io.FileSystemResource
import org.springframework.http.MediaType

/**
 * A work's picture as the browser asks for it: downloaded from the host once and served from its file after; its
 * original, not kept, asked of the site; one the host has not, the browser sent to the host for it.
 */
class PictureDownloadSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val sites: FakeSites,
    private val captures: CaptureController,
    private val items: ItemsController,
) {
    /** The requests of the sites made before the scenario listened to the host of the pictures. */
    private var since = 0

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun picture(source: String, work: String, position: Int, full: Boolean) =
        items.getPicture(source, idOf(source, work), position, full)

    /** The page of the work naming its picture [name], whatever the host of the pictures gives of it. */
    @Given("the site {string} has the work {string} of the picture {string}")
    fun work(source: String, work: String, name: String) {
        siteWorks.send(
            source,
            mapOf(
                "work" to work,
                "title" to "Cover",
                "tags" to "cover",
                "annotation" to "A work with a cover",
                "pictures" to name,
            ),
        )
    }

    @Given("the requests of the host of the pictures are counted from now")
    fun counted() {
        since = sites.asked.size
    }

    @Then("the picture {int} of the work {string} of {string} is given of its file, of the colour {string}")
    fun given(position: Int, work: String, source: String, rgb: String) {
        val given = picture(source, work, position, false)
        assertEquals(200, given.statusCode.value())
        assertEquals(MediaType.IMAGE_PNG, given.headers.contentType)
        val bytes = (given.body as FileSystemResource).file.readBytes()
        assertTrue(bytes.contentEquals(HostedPictures.picture(rgb.toInt(HEX))), "the picture the host gave")
    }

    @Then("the host of the pictures was asked for {string} alone since counted")
    fun askedAlone(name: String) {
        val base = HostedPictures.BASE
        val hits = sites.asked.drop(since).filter { it.startsWith(base) }.map { it.removePrefix("$base/") }
        assertEquals(listOf(name), hits)
    }

    @Then("the original of the picture {int} of the work {string} of {string} is asked of the site")
    fun original(position: Int, work: String, source: String) =
        assertEquals(302, picture(source, work, position, true).statusCode.value())

    @Then("the browser is sent for the picture {int} of the work {string} of {string} to the host's {string}")
    fun sentToHost(position: Int, work: String, source: String, name: String) {
        val sent = picture(source, work, position, false)
        assertEquals(302, sent.statusCode.value())
        assertEquals("${HostedPictures.BASE}/$name", sent.headers.location.toString())
    }

    @Then("there is no picture {int} of the work {string} of {string}")
    fun none(position: Int, work: String, source: String) =
        assertNotFound(Refusal.NO_SUCH_PICTURE) { picture(source, work, position, false) }

    private companion object {
        const val HEX = 16
    }
}
