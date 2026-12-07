package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the application shows of a work: its screen, as the user reads it, and the work read anew of its site. */
class WorkSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val items: ItemsController,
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

    /**
     * Whether the work's chapters have their texts, a row a chapter by its id on the site and "yes" or "no": a text
     * read as the screen reads a chapter opened, none refused as not found.
     */
    @Then("the work {string} of {string} has the texts of its chapters:")
    fun chapterTexts(siteId: String, source: String, rows: DataTable) {
        val id = idOf(source, siteId)
        val parts = screen(source, siteId).parts
        rows.asLists().forEach { (part, has) ->
            assertEquals(has == "yes", parts.single { it.partId == part }.hasText, "the text of $part")
            if (has == "yes") {
                val text = items.getPart(source, id, part!!).body!!
                assertEquals(part, text.partId)
                assertTrue(text.content.isNotBlank(), "the text of $part")
            } else assertNotFound(Refusal.NO_SUCH_PART) { items.getPart(source, id, part!!) }
        }
    }

    /** The review as the screen shows it: "an excerpt", ending with "...", or "whole". */
    @Then("the review {string} of the work {string} of {string} is shown {}")
    fun reviewShown(reviewId: String, siteId: String, source: String, shown: String) {
        val content = screen(source, siteId).reviews.single { it.reviewId == reviewId }.content
        val excerpt = content.trimEnd().endsWith("...")
        assertEquals(
            when (shown) {
                "an excerpt" -> true
                "whole" -> false
                else -> error("a review shown \"$shown\"")
            },
            excerpt,
            content,
        )
    }
}
