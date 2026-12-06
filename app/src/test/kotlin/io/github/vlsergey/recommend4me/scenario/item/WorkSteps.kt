package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the application shows of a work: its screen, as the user reads it, and the search of it by its address. */
class WorkSteps(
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
        captures.capturePage(CaptureRequest("https://$source.example/work/$siteId", "$siteId|$title||||"))
        contexts
            .of(source)
            .items
            .saveParts(
                idOf(source, siteId),
                (0 until count).map { k -> PartData("p$k", k, "Chapter $k", text) },
            )
        background.run()
    }

    @Then("the work {string} of {string} is titled {string}")
    fun titled(siteId: String, source: String, title: String) =
        assertEquals(title, screen(source, siteId).summary.title)

    /** The authors of the work as its screen names them on its site [source], in their order, by commas. */
    @Then("the work {string} of {string} is by {string}")
    fun by(siteId: String, source: String, authors: String) =
        assertEquals(authors, screen(source, siteId).sites.single { it.source == source }.authors.joinToString(", "))

    /** The names of the work's values of a facet of its site, in their order, by commas. */
    @Then("the work {string} of {string} has the {string} {string}")
    fun valuesOf(siteId: String, source: String, facet: String, names: String) =
        assertEquals(
            names,
            screen(source, siteId).allFacets.single { it.facet == facet }.propertyValues.joinToString(", ") { it.name },
        )

    /** A value among the work's values of a facet, by its name, whatever else it has. */
    @Then("the work {string} of {string} has the {string} {string} among its values")
    fun valueAmong(siteId: String, source: String, facet: String, name: String) {
        val values = screen(source, siteId).allFacets.single { it.facet == facet }.propertyValues.map { it.name }
        assertTrue(name in values, "$values")
    }

    /** The names of the values of a facet as the site of the work gives them, on the work's tab of its sites. */
    @Then("the site of the work {string} of {string} says its {string} are {string}")
    fun siteSays(siteId: String, source: String, facet: String, names: String) =
        assertEquals(
            names,
            screen(source, siteId)
                .sites
                .single { it.source == source }
                .facets
                .singleOrNull { it.key == facet }
                ?.names
                ?.joinToString(", "),
        )

    /** No value of a facet the site of the work gives it, on the work's tab of its sites. */
    @Then("the site of the work {string} of {string} gives it no {string}")
    fun siteSaysNone(siteId: String, source: String, facet: String) {
        val said = screen(source, siteId).sites.single { it.source == source }.facets.singleOrNull { it.key == facet }
        assertTrue(said == null || said.names.isEmpty(), "${said?.names}")
    }

    /** A number of the work as its site gives it, on the work's tab of its sites; "none" of one it gives not. */
    @Then("the site of the work {string} of {string} says its number {string} is {string}")
    fun siteNumber(siteId: String, source: String, key: String, value: String) =
        assertEquals(
            value.takeUnless { it == "none" }?.toDouble(),
            screen(source, siteId).sites.single { it.source == source }.numbers.singleOrNull { it.key == key }?.value,
        )

    /** A value among those of a facet as the site of the work gives them, on the work's tab of its sites. */
    @Then("the site of the work {string} of {string} says its {string} include {string}")
    fun siteSaysAmong(siteId: String, source: String, facet: String, name: String) {
        val said = screen(source, siteId).sites.single { it.source == source }.facets.single { it.key == facet }.names
        assertTrue(name in said, said.toString())
    }

    /** A text of the work as its site gives it, on the work's tab of its sites. */
    @Then("the site of the work {string} of {string} says its text {string} is {string}")
    fun siteText(siteId: String, source: String, key: String, text: String) =
        assertEquals(
            text,
            screen(source, siteId)
                .sites
                .single { it.source == source }
                .texts
                .single { it.key == key }
                .let {
                    it.siteContent ?: it.content
                },
        )

    @Then("the work {string} of {string} links to its page {string}")
    fun at(siteId: String, source: String, url: String) = assertEquals(url, screen(source, siteId).summary.url)

    /** The user's own marks of the work on its site as its card shows them — "liked yes, read yes" —, by their keys. */
    @Then("the user's marks of the work {string} of {string} on its site are {string}")
    fun marks(siteId: String, source: String, marks: String) =
        assertEquals(
            marks,
            screen(source, siteId)
                .summary
                .signals
                .orEmpty()
                .entries
                .sortedBy { it.key }
                .joinToString(", ") { "${it.key} ${it.value}" },
        )

    @Then("the work {string} of {string} has {int} chapters, the first titled {string}")
    fun chapters(siteId: String, source: String, count: Int, first: String) {
        val parts = screen(source, siteId).parts
        assertEquals(count, parts.size)
        assertEquals(first, parts.minBy { it.position }.title)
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

    @Then("the work {string} of {string} has {int} reviews, the review {string} by {string}")
    fun reviews(siteId: String, source: String, count: Int, reviewId: String, author: String) {
        val screen = screen(source, siteId)
        assertEquals(count, screen.reviewCount ?: screen.reviews.size)
        assertEquals(author, screen.reviews.single { it.reviewId == reviewId }.author)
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
