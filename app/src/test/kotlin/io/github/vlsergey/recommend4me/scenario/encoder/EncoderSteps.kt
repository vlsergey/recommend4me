package io.github.vlsergey.recommend4me.scenario.encoder

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.SitePlugins
import io.github.vlsergey.recommend4me.model.ModelController
import kotlin.test.assertEquals

/** The encoder of the texts as the user has it: its model in the folder of the models, or not there yet. */
class EncoderSteps(private val encoder: SitePlugins.WordsEncoder, private val model: ModelController) {
    /** The model of the texts not in the folder of the models, as on the first start before the user put it there. */
    @Given("the model of the texts is not in the folder of the models")
    fun missing() {
        encoder.inFolder = false
    }

    @Then("the page of the model of {string} tells the model of the texts is not found")
    fun notFound(type: String) = assertEquals(false, model.getModel(type).body!!.textEncoderReady)

    /** The model of the texts in its folder again after every scenario, whatever it did. */
    @After
    fun inFolder() {
        encoder.inFolder = true
    }
}
