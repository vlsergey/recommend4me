package io.github.vlsergey.recommend4me.scenario.picture

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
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
    private val stores: Stores,
    private val sites: FakeSites,
    private val items: ItemsController,
) {
    /** The requests of the sites made before the scenario listened to the host of the pictures. */
    private var since = 0

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @Given("the requests of the host of the pictures are counted from now")
    fun counted() {
        since = sites.asked.size
    }

    @Then("the host of the pictures was asked for {string} alone since counted")
    fun askedAlone(name: String) {
        val base = HostedPictures.BASE
        val hits = sites.asked.drop(since).filter { it.startsWith(base) }.map { it.removePrefix("$base/") }
        assertEquals(listOf(name), hits)
    }

    /**
     * What the browser is given asking for the pictures of the rows, by their places ("picture"), of their size shown
     * or of their "original": "its file, of the colour <rgb in hex>", "sent to the site", "sent to the host's <name>",
     * "refused, no such picture".
     */
    @Then("the browser asking for the pictures of the work {string} of {string} is given:")
    fun given(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val position = row["picture"].orEmpty().toInt()
            val full = row["size"] == "original"
            val given = row["given"].orEmpty()
            val id = idOf(source, work)
            when {
                given.startsWith(FILE) -> {
                    val picture = items.getPicture(source, id, position, full)
                    assertEquals(200, picture.statusCode.value())
                    assertEquals(MediaType.IMAGE_PNG, picture.headers.contentType)
                    val bytes = (picture.body as FileSystemResource).file.readBytes()
                    val rgb = given.removePrefix(FILE).toInt(HEX)
                    assertTrue(bytes.contentEquals(HostedPictures.picture(rgb)), "the picture the host gave")
                }
                given == "sent to the site" ->
                    assertEquals(302, items.getPicture(source, id, position, full).statusCode.value())
                given.startsWith(HOST) -> {
                    val sent = items.getPicture(source, id, position, full)
                    assertEquals(302, sent.statusCode.value())
                    assertEquals("${HostedPictures.BASE}/${given.removePrefix(HOST)}", sent.headers.location.toString())
                }
                given == "refused, no such picture" ->
                    assertNotFound(Refusal.NO_SUCH_PICTURE) { items.getPicture(source, id, position, full) }
                else -> error("no answer \"$given\" of a picture")
            }
        }

    private companion object {
        const val HEX = 16
        const val FILE = "its file, of the colour "
        const val HOST = "sent to the host's "
    }
}
