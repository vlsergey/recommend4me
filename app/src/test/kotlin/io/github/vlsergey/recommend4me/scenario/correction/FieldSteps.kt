package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FieldCorrection
import io.github.vlsergey.recommend4me.api.model.ItemDetails
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The user's word on a work's fields: a correction over the site's word, and its taking back. */
class FieldSteps(private val stores: Stores, private val corrections: CorrectionsController) {
    /** The work as the last answer showed it. */
    private var shown: ItemDetails? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @When("the user corrects the field {string} of the work {string} of {string} to {string}")
    fun corrected(field: String, work: String, source: String, content: String) {
        shown = corrections.correctField(source, idOf(source, work), field, FieldCorrection(content)).body
    }

    @When("the user takes back the correction of the field {string} of the work {string} of {string}")
    fun takenBack(field: String, work: String, source: String) {
        shown = corrections.uncorrectField(source, idOf(source, work), field).body
    }

    @Then("the work {string} of {string} is titled {string}, the user's word")
    fun userTitle(work: String, source: String, title: String) = titled(work, source, title, true)

    @Then("the work {string} of {string} is titled {string}, the site's word")
    fun siteTitle(work: String, source: String, title: String) = titled(work, source, title, false)

    private fun titled(work: String, source: String, title: String, corrected: Boolean) {
        val details = shown!!
        assertEquals(idOf(source, work), details.summary.item)
        assertEquals(title to corrected, details.summary.title to details.titleCorrected)
    }

    /** The text [key] of the work as the last answer showed it: the user's word, the site's kept beside it. */
    @Then("the work's text {string} is {string}, the user's word, the site's {string} kept")
    fun userText(key: String, content: String, site: String) {
        val text = shown!!.texts.single { it.key == key }
        assertEquals(Triple(content, true, site), Triple(text.content, text.corrected, text.siteContent))
    }

    @Then("the user's correction of the field {string} of the work {string} of {string} is refused")
    fun refused(field: String, work: String, source: String) {
        assertFailsWith<Refused> { corrections.correctField(source, idOf(source, work), field, FieldCorrection("x")) }
    }
}
