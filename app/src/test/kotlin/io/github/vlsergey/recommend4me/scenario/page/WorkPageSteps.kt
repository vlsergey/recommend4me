package io.github.vlsergey.recommend4me.scenario.page

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CardsRequest
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.PageView
import io.github.vlsergey.recommend4me.api.model.WholeText
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus

/**
 * The site's own page as the extension marks it up: a work's page with what the application knows of it — its fields by
 * the keys of their labels, the application's in the standard namespace, the site's own in its own, a field of no value
 * too —; the cards of a list with the works' grades; a page of no work, of no site; a work found for a link by the
 * address of its page, never by a piece of its title. A work captured just now judged as its page is opened, its texts
 * encoded on the spot, the model of the grades untouched.
 */
class WorkPageSteps(
    private val stores: Stores,
    private val pages: PagesController,
    private val items: ItemsController,
    private val search: SearchController,
    private val models: ModelsController,
) {
    /** The page opened last. */
    private var opened: PageView? = null

    /** When the model of the grades was fitted as the page was opened last. */
    private var fittedBefore: OffsetDateTime? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun pageOf(source: String, work: String) = pages.getPage("https://$source.example/work/$work").body!!

    /** The works' fields the models give: of the tags and of the line of the pairings. */
    private fun worked(facets: List<ItemFacet>) = facets.filter { it.facet == "tags" || it.facet == "pairing" }

    @Then("the page {string} is of the work {string} of {string}, its fields marked after {string}")
    fun ofWork(url: String, work: String, source: String, after: String) {
        val page = pages.getPage(url).body!!
        assertEquals(source to idOf(source, work), page.source to page.itemId)
        assertEquals(after, page.decor.facets.single().after)
        assertNotNull(page.item)
    }

    @Then("on the page of the work {string} of {string} the field {string} is told by the key {string}")
    fun labelled(work: String, source: String, facet: String, key: String) =
        assertEquals(key, pageOf(source, work).item!!.facets.single { it.facet == facet }.labelKey)

    @Then("the cards of the list {string} of the links {string} are of {string} alone, graded {int}")
    fun cards(list: String, links: String, link: String, grade: Int) {
        val cards = pages.getCards(CardsRequest(list, links.split(", "))).body!!
        assertEquals(listOf(link to grade), cards.map { it.link to it.grade })
    }

    @Then("the works of {string} found for the link {string} are the work {string} of {string}")
    fun found(type: String, link: String, work: String, source: String) =
        assertEquals(listOf(idOf(source, work)), search.lookupItems(type, link).body!!.map { it.item })

    @Then("no work of {string} is found for {string}")
    fun noneFound(type: String, link: String) = assertTrue(search.lookupItems(type, link).body!!.isEmpty())

    @Then("the page {string} is of no work") fun noWork(url: String) = assertNull(pages.getPage(url).body!!.item)

    @Then("the page {string} is of no site")
    fun noSite(url: String) = assertNotFound(Refusal.NO_SOURCE_OF_PAGE) { pages.getPage(url) }

    /** The extension's button of the whole text: where it asks, and the chapters with their text it tells beside it. */
    @Then("the page {string} offers the whole text at {string}, {int} of its {int} chapters with text")
    fun wholeText(url: String, at: String, withText: Int, parts: Int) =
        assertEquals(WholeText(at, parts, withText), pages.getPage(url).body!!.wholeText)

    @Then("the page {string} offers no whole text")
    fun noWholeText(url: String) = assertNull(pages.getPage(url).body!!.wholeText)

    /** When the model of the grades of the content type of [source] was fitted, as the page of the models shows it. */
    private fun gradesFitted(source: String) =
        models.listModels(stores.typeOf(source).id).body!!.single { it.kind == ModelState.Kind.GRADE }.fittedAt

    /** The page of the work opened in the browser; when the model of the grades was fitted as it was opened. */
    @When("the page of the work {string} of {string} is opened")
    fun opens(work: String, source: String) {
        fittedBefore = gradesFitted(source)
        val page = pages.getPage("https://$source.example/work/$work")
        assertEquals(HttpStatus.OK, page.statusCode)
        opened = page.body
    }

    /** Opened, it is judged by its texts at once: on its page, on its screen. */
    @Then("the page and the screen of the work {string} of {string} give every tag a chance")
    fun judged(work: String, source: String) {
        val onPage = worked(opened!!.item!!.facets)
        assertTrue(onPage.single { it.facet == "tags" }.propertyValues.all { it.chance != null }, "judged $onPage")
        val facets = items.getItemFacets(source, idOf(source, work))
        assertEquals(HttpStatus.OK, facets.statusCode)
        assertTrue(worked(facets.body!!).single { it.facet == "tags" }.propertyValues.all { it.chance != null })
    }

    /** Of a model of the grades kept, the work's expectation made by it as it is opened, the model untouched. */
    @Then("the screen of the work {string} of {string} shows its expectation of the model kept, the model untouched")
    fun expected(work: String, source: String) {
        assertNotNull(fittedBefore, "the model of the grades kept")
        val made = items.getItemPrediction(source, idOf(source, work)).body!!
        assertTrue(made.prediction != null, "the work's expectation made as it is opened")
        assertEquals(fittedBefore, gradesFitted(source), "the model of the grades untouched")
    }
}
