package io.github.vlsergey.recommend4me.scenario.picture

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.setvector.SetKind
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.springframework.http.MediaType

/**
 * The pictures of a work as a site's page lists them — its cover, then its screenshots —, the host of the pictures
 * giving each ([HostedPictures.BASE]) — or not answering at first —, and what the application made of them: downloaded,
 * analysed by the picture encoder of the tests, the sets of a work's screenshots.
 */
class PictureSteps(
    private val stores: Stores,
    private val sites: FakeSites,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The host of the pictures gives at [name] a picture of the colour [rgb] (hex), as a PNG. */
    @Given("the host of the pictures gives {string} of the colour {string}")
    fun coloured(name: String, rgb: String) =
        sites.answers("${HostedPictures.BASE}/$name", HostedPictures.picture(rgb.toInt(HEX)), PNG)

    /**
     * What the host of the pictures gives at the name of every row, "as": "the colour <rgb in hex>", "a colour of its
     * own", "the file <a picture kept in the tests' resources>", "no picture" (bytes that are none), "nothing the first
     * time" (refused, as by a host down); of a row of a "count", as many pictures, "#" in the name their number from 1.
     */
    @Given("the host of the pictures gives:")
    fun gives(rows: DataTable) =
        rows.asMaps().forEachIndexed { r, row ->
            val count = row["count"]?.takeIf { it.isNotEmpty() }?.toInt() ?: 1
            (1..count).forEach { k ->
                give(row["picture"].orEmpty().replace("#", "$k"), row["as"].orEmpty(), k + r * ROW)
            }
        }

    private fun give(name: String, what: String, number: Int) {
        val address = "${HostedPictures.BASE}/$name"
        when {
            what.startsWith(COLOUR) -> coloured(name, what.removePrefix(COLOUR))
            what == "a colour of its own" ->
                sites.answers(address, HostedPictures.picture(OTHERS[number % OTHERS.size] + number), PNG)
            what.startsWith(FILE) -> {
                val saved = what.removePrefix(FILE)
                val bytes = javaClass.getResource("/$saved")?.readBytes() ?: error("No picture saved as $saved")
                sites.answers(address, bytes, MediaType.parseMediaType("image/avif"))
            }
            what == "no picture" -> sites.answers(address, "no picture at all".toByteArray(), PNG)
            what == "nothing the first time" -> sites.silentAt(address, 1)
            else -> error("no picture given as \"$what\"")
        }
    }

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

    /**
     * Every picture of the work, a row a picture in the order of their places — the cover first —: "analysed" (yes,
     * no), and what it is "told" when it could not be (empty when nothing failed of it).
     */
    @Then("the pictures of the work {string} of {string} are:")
    fun are(work: String, source: String, rows: DataTable) {
        val pictures = items.getItem(source, idOf(source, work)).body!!.pictures
        assertEquals(
            rows.asMaps().map { listOf(it["analysed"], it["told"].orEmpty()) },
            pictures.map { listOf(if (it.analyzed) "yes" else "no", it.error.orEmpty()) },
        )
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
        const val HEX = 16
        const val COLOUR = "the colour "
        const val FILE = "the file "

        val PNG: MediaType = MediaType.IMAGE_PNG

        /** The numbers a row of pictures each of a colour of its own adds to its colours: a row apart from another. */
        const val ROW = 50

        /** The colours of the pictures each of a colour of its own, its number added. */
        val OTHERS = listOf(0xC03020, 0x20C0B0, 0xB0B020, 0x9030C0, 0xE08040, 0x30E070, 0x7070F0, 0xF070B0, 0x606060)
    }
}
