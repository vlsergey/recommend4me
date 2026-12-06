package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ScorerChoice
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.plugin.Plugins
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The models of a content type as the user has them fitted on the page of the models, by the scorer chosen. */
class ModelSteps(
    private val model: ModelController,
    private val models: ModelsController,
    private val plugins: Plugins,
    private val background: HeldBackground,
) {
    /** Of every scorer, the model of the grades it fitted: the scorer to the setting it was fitted with. */
    private val fitted = LinkedHashMap<String, String?>()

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

    /**
     * The parts of the input of the model of the grades weighed, as the user presses for it: "cautiously" — of the
     * weights within the error of the best, the nearest to 1 —, or "by the best" measured.
     */
    @When("the user has the parts of the input of {string} weighed {}")
    fun weighed(type: String, how: String) {
        assertEquals(202, model.measureWeighing(type, how == "cautiously").statusCode.value())
        background.run()
    }

    @Then("the weighing of the parts of {string} is shown")
    fun weighingShown(type: String) = assertEquals(200, model.getWeighing(type).statusCode.value())

    /** Among the parts measured, the likeness of the works' reviews to those the user marked. */
    @Then("the worth of the parts of {string} tells what the likeness of the reviews marked is worth")
    fun reviewsWorth(type: String) {
        val parts = model.getPartWorth(type).body!!.parts
        assertTrue(parts.any { it.part == FeatureNames.REVIEWS }, "${parts.map { it.part }}")
    }

    /** Among the parts measured, the number [number] of the works ([FeatureNames.number]), its worth told. */
    @Then("the worth of the parts of {string} tells what the {word} of the works are worth")
    fun numberWorth(type: String, number: String) {
        val parts = model.getPartWorth(type).body!!.parts
        assertTrue(parts.any { it.part == FeatureNames.number(number) }, "${parts.map { it.part }}")
    }

    /** Every scorer of the build chosen in turn and the model of the grades fitted by it; the first chosen back. */
    @When("the user has the model of the grades of {string} fitted by every scorer")
    fun fittedByEvery(type: String) {
        val before = plugins.scorer(type)!!.id
        plugins.scorers.forEach { scorer ->
            assertEquals(200, model.chooseScorer(type, ScorerChoice(scorer.id)).statusCode.value())
            model.trainModel(type)
            background.run()
            val grades = models.listModels(type).body!!.single { it.id == "grade" }
            fitted[scorer.id] = grades.method?.takeIf { it == scorer.id }?.let { grades.settings.values.firstOrNull() }
        }
        model.chooseScorer(type, ScorerChoice(before))
        background.run()
    }

    /** A field's model as the page of the models shows it: fitted, of the works the user answered on. */
    @Then("the page of the models of {string} shows the field {string} of {string} learnt")
    fun fieldLearnt(type: String, facet: String, source: String) {
        val field = models.listModels(type).body!!.single { it.source == source && it.facet == facet }
        assertTrue(field.fittedAt != null && (field.items ?: 0) > 0, "$field")
    }

    @Then("every scorer fitted the model of the grades of its own setting")
    fun everyFitted() {
        assertEquals(plugins.scorers.map { it.id }, fitted.keys.toList())
        assertTrue(fitted.values.all { it != null }, "$fitted")
    }
}
