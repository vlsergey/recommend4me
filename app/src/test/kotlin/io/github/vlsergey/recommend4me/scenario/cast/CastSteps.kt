package io.github.vlsergey.recommend4me.scenario.cast

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.cast.CastController
import io.github.vlsergey.recommend4me.cast.CastReading
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.settings.Settings
import kotlin.test.assertEquals

/** The way a field of a source reads the line of the cast the site gives, as the page of the models chooses it. */
class CastSteps(
    private val casts: CastController,
    private val settings: Settings,
    private val background: HeldBackground,
) {
    /** The way chosen before the scenario chose one: what it chooses back. */
    private var before: String? = null

    @When("the user chooses the way {string} the field {string} of {string} of {string} reads the cast")
    fun chosen(way: String, facet: String, source: String, type: String) {
        before = settings.get(CastReading.setting(source, facet))
        assertEquals(204, casts.chooseFacetCast(type, source, facet, MethodChoice(way)).statusCode.value())
        assertEquals(way, settings.get(CastReading.setting(source, facet)))
        background.run()
    }

    @Then("a way {string} the field {string} of {string} of {string} reads the cast is refused")
    fun refused(way: String, facet: String, source: String, type: String) =
        assertNotFound(Refusal.NO_SCORER) { casts.chooseFacetCast(type, source, facet, MethodChoice(way)) }

    @When("the user chooses back the way the field {string} of {string} of {string} read the cast")
    fun chosenBack(facet: String, source: String, type: String) {
        val way = before ?: return
        assertEquals(204, casts.chooseFacetCast(type, source, facet, MethodChoice(way)).statusCode.value())
        background.run()
    }
}
