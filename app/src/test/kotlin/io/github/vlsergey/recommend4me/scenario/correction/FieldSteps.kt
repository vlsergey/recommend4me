package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FieldCorrection
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The user's word on a work's fields — its title, a text, a number its site keeps —: a correction over the site's word,
 * which stays as it was, and its taking back; a field the site does not keep refused.
 */
class FieldSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val items: ItemsController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** Every field of the rows corrected to its value — "title", "text:<key>", "number:<key>" —, or "taken back". */
    @When("the user corrects the work {string} of {string}:")
    fun corrected(work: String, source: String, fields: Map<String, String>) {
        val id = idOf(source, work)
        fields.forEach { (field, value) ->
            if (value == "taken back") corrections.uncorrectField(source, id, field)
            else corrections.correctField(source, id, field, FieldCorrection(value))
        }
    }

    /**
     * Every field of the rows as the work's screen shows it: its value, said by "the user" or "the site", and of a text
     * the site's own kept beside the user's.
     */
    @Then("the fields of the work {string} of {string} show:")
    fun shows(work: String, source: String, rows: DataTable) {
        val details = items.getItem(source, idOf(source, work)).body!!
        rows.asMaps().forEach { row ->
            val field = row["field"].orEmpty()
            val shown =
                if (field == "title") listOf(details.summary.title, saidBy(details.titleCorrected), "")
                else {
                    val text = details.texts.single { it.key == field.removePrefix("text:") }
                    listOf(text.content, saidBy(text.corrected), text.siteContent.orEmpty())
                }
            assertEquals(listOf(row["value"], row["said by"], row["site's"].orEmpty()), shown, field)
        }
    }

    private fun saidBy(corrected: Boolean?) = if (corrected == true) "the user" else "the site"

    /** Every field of the rows refused a correction: one the work's site does not keep. */
    @Then("correcting the work {string} of {string} is refused:")
    fun refused(work: String, source: String, fields: List<String>) {
        val id = idOf(source, work)
        fields.forEach { field ->
            assertFailsWith<Refused>(field) { corrections.correctField(source, id, field, FieldCorrection("x")) }
        }
    }
}
