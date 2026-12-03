package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The fields the model works out of a work its site is silent of — its kind, its age rating —, learnt of the works the
 * user answered on of a site of their own: the kind suggested on the site's page of the work, the age rating given it.
 */
class LayerSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val pages: PagesController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The site's page of a work sent, of the [text], of no fandom: of no kind nor age rating the site says. */
    private fun capture(source: String, work: String, text: String) =
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", "$work|A tale of $work||$text||"))

    /** A work the site's page gives, of the [text]; its text encoded in the background. */
    @Given("the site {string} has the work {string} of the text {string}")
    fun work(source: String, work: String, text: String) {
        capture(source, work, text)
        background.run()
    }

    /** The works "<[prefix]>1" to "<[prefix]><[count]>" the site's pages give, each of the [text]. */
    @Given("the site {string} has {int} works {string} of the text {string}")
    fun works(source: String, count: Int, prefix: String, text: String) {
        (1..count).forEach { capture(source, "$prefix$it", text) }
        background.run()
    }

    /**
     * The user says every work "<[prefix]>1" to "<[prefix]><[count]>" has the value [key] of the [facet]; the models
     * learn of it in the background.
     */
    @When("the user says the {int} works {string} of {string} have the {string} {string}")
    fun said(count: Int, prefix: String, source: String, facet: String, key: String) {
        (1..count).forEach { k ->
            corrections.correctFacet(source, idOf(source, "$prefix$k"), FacetCorrection(facet, added = true, key = key))
        }
        background.run()
    }

    /** A value of a field the site's page of the work suggests, as the extension shows it on the page, by its name. */
    @Then("the page of the work {string} of {string} suggests the {string} {string} named {string}")
    fun suggests(work: String, source: String, facet: String, key: String, name: String) {
        val page = pages.getPage("https://$source.example/work/$work").body!!.item!!
        val suggested = page.suggestions.singleOrNull { it.facet == facet }?.suggested.orEmpty()
        val value = assertNotNull(suggested.singleOrNull { it.key == key }, "$key among $suggested")
        assertEquals(name, value.name)
    }

    /** The work given a value of the field by the model, its likeliest, however unlikely: every work has one. */
    @Then("the work {string} of {string} is given an {string} by the model, not likely")
    fun givenUnlikely(work: String, source: String, facet: String) {
        val values = items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == facet }
        val given = values.propertyValues.filter { it.inferred == true && it.offered != true }
        assertEquals(listOf(false), given.map { it.likely }, "${values.propertyValues}")
    }

    companion object {
        /** The site of these scenarios alone: its models of its own works. */
        const val SITE = "layersite"
    }
}
