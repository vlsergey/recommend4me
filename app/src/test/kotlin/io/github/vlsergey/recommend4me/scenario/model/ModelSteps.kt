package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.setvector.SetKind
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The model of the grades of a content type as the user has it fitted and measured on the page of the models, and what
 * the page shows of it.
 */
class ModelSteps(
    private val model: ModelController,
    private val models: ModelsController,
    private val background: HeldBackground,
    private val items: ItemsController,
    private val stores: Stores,
) {
    /**
     * The explanation of the work's expected grade tells nothing of the text of its chapters: the model of the grades
     * reads no vectors of their windows, no set of them among its blocks (owner, 2026-12-14: "the vectors of the texts
     * of the work's chapters must IN NO WAY influence the grade").
     */
    @Then("the expectation of the work {string} of {string} is moved by nothing of the text of its chapters")
    fun noChapterText(work: String, source: String) {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        val features = items.getItemPrediction(source, id).body!!.explanation.flatMap { it.features }.map { it.feature }
        assertTrue(features.isNotEmpty(), "the expectation of $work explained")
        // The sets it reads are the screenshots and the reviews alone
        val sets = features.filter { it.startsWith(SET) }
        assertTrue(SetKind.entries.map { it.key }.containsAll(sets), "$sets")
    }

    /** The model of the grades fitted by the scorer chosen, as the user presses for it. */
    @When("the user has the model of the grades of {string} fitted")
    fun fitted(type: String) {
        model.trainModel(type)
        background.run()
    }

    /** What every part of the input of the model of the grades is worth measured, as the user presses for it. */
    @When("the user has the worth of every part of the input of {string} measured")
    fun worthMeasured(type: String) {
        assertEquals(202, model.measurePartWorth(type).statusCode.value())
        background.run()
    }

    /** Among the parts measured, the number [number] of the works ([FeatureNames.number]), its worth told. */
    @Then("the worth of the parts of {string} tells what the {word} of the works are worth")
    fun numberWorth(type: String, number: String) {
        val parts = model.getPartWorth(type).body!!.parts
        assertTrue(parts.any { it.part == FeatureNames.number(number) }, "${parts.map { it.part }}")
    }

    /** A field's model as the page of the models shows it: fitted, of the works the user answered on. */
    @Then("the page of the models of {string} shows the field {string} of {string} learnt")
    fun fieldLearnt(type: String, facet: String, source: String) {
        val field = models.listModels(type).body!!.single { it.source == source && it.facet == facet }
        assertTrue(field.fittedAt != null && (field.items ?: 0) > 0, "$field")
    }

    /**
     * What the page of the models shows of the model of the grades, a row a fact: "trained" (yes, no), the "scorers" it
     * may be fitted by, in their order, "parts weighed" (yes, no), "whole model's worth measured" (yes, no), "parts'
     * worth measured, among others" — the keys of the labels of the parts named, among those measured.
     */
    @Then("the page of the models of {string} shows:")
    fun shows(type: String, rows: DataTable) =
        rows.asLists().forEach { (fact, value) ->
            val expected = value.orEmpty()
            when (fact) {
                "trained" -> assertEquals(expected, yes(model.getModel(type).body!!.trained), fact)
                "scorers" -> assertEquals(expected, model.getModel(type).body!!.scorers.joinToString(", ") { it.id })
                "parts weighed" -> assertEquals(expected, yes(model.getWeighing(type).statusCode.value() == OK), fact)
                "whole model's worth measured" ->
                    assertEquals(expected, yes(model.getPartWorth(type).body?.full != null))
                "parts' worth measured, among others" -> {
                    val parts = model.getPartWorth(type).body!!.parts
                    val measured = parts.filter { it.metrics != null }.map { it.labelKey }
                    assertTrue(measured.containsAll(expected.split(", ")), "$expected among $measured")
                }
                else -> error("no fact \"$fact\" of the page of the models")
            }
        }

    private fun yes(fact: Boolean) = if (fact) "yes" else "no"

    private companion object {
        const val OK = 200

        /** What the key of a block of a set begins with. */
        const val SET = "set:"
    }
}
