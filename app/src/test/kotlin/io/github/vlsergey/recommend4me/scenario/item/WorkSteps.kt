package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the application shows of a work: its screen, as the user reads it, and the search of it by its address. */
class WorkSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val items: ItemsController,
    private val search: SearchController,
    private val captures: CaptureController,
    private val contexts: SourceContexts,
    private val background: HeldBackground,
) {
    /** The application's number of the work the site [source] names [siteId]. */
    private fun idOf(source: String, siteId: String): Long =
        stores.source(source)?.items?.idOf(siteId) ?: error("$source has no work $siteId")

    private fun screen(source: String, siteId: String) = items.getItem(source, idOf(source, siteId)).body!!

    /** A work the site's page gives, of [count] chapters of one [text], each read in the background. */
    @Given("the site {string} has the work {string} titled {string} of {int} chapters, each:")
    fun chaptered(source: String, siteId: String, title: String, count: Int, text: String) {
        siteWorks.send(source, mapOf("work" to siteId, "title" to title, "annotation" to ""))
        contexts
            .of(source)
            .items
            .saveParts(
                idOf(source, siteId),
                (0 until count).map { k -> PartData("p$k", k, "Chapter $k", text) },
            )
        background.run()
    }

    /** The work read anew of its site by its plugin, as the user presses for it on its screen. */
    @When("the user asks for the work {string} of {string} anew")
    fun readAnew(siteId: String, source: String) =
        assertEquals(200, items.refreshItem(source, idOf(source, siteId)).statusCode.value())

    @Then("the work {string} of {string} has the text of its chapter {string}")
    fun chapterText(siteId: String, source: String, part: String) {
        assertEquals(true, screen(source, siteId).parts.single { it.partId == part }.hasText, "the text of $part")
        // Read as the screen reads a chapter opened
        val text = items.getPart(source, idOf(source, siteId), part).body!!
        assertEquals(part, text.partId)
        assertTrue(text.content.isNotBlank(), "the text of $part")
    }

    @Then("the work {string} of {string} has no text of its chapter {string}")
    fun noChapterText(siteId: String, source: String, part: String) {
        assertEquals(false, screen(source, siteId).parts.single { it.partId == part }.hasText, "the text of $part")
        assertNotFound(Refusal.NO_SUCH_PART) { items.getPart(source, idOf(source, siteId), part) }
    }

    @Then("the review {string} of the work {string} of {string} ends with {string}")
    fun reviewEnds(reviewId: String, siteId: String, source: String, end: String) {
        val content = screen(source, siteId).reviews.single { it.reviewId == reviewId }.content
        assertTrue(content.trimEnd().endsWith(end), content)
    }

    @Then("the review {string} of the work {string} of {string} no longer ends with {string}")
    fun reviewWhole(reviewId: String, siteId: String, source: String, end: String) {
        val content = screen(source, siteId).reviews.single { it.reviewId == reviewId }.content
        assertTrue(!content.trimEnd().endsWith(end), content)
    }

    @Then("the address {string} finds the work {string} of {string} among the {string}")
    fun found(address: String, siteId: String, source: String, type: String) =
        assertEquals(
            listOf(idOf(source, siteId)),
            search.lookupItems(type, address).body!!.filter { it.source == source }.map { it.item },
        )
}
