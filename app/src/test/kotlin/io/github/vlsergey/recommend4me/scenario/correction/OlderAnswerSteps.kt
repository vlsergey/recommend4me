package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Duration
import java.time.Instant
import kotlin.test.assertTrue
import org.springframework.boot.SpringApplication
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ConfigurableApplicationContext

/**
 * The user's answers an older version kept on a site's own values, before the layer had a facet of its own — and what a
 * start of the application makes of them.
 */
class OlderAnswerSteps(
    private val stores: Stores,
    private val context: ConfigurableApplicationContext,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The answer as an older version kept it: on the site's own facet, which no answer is given on any more. */
    @Given("an older version kept the user's word that the work {string} of {string} has the site's {string} {string}")
    fun keptBefore(work: String, source: String, facet: String, value: String) =
        stores.source(source)!!.corrections.setFacet(idOf(source, work), facet, value, true, value, Instant.now())

    @When("the application starts")
    fun started() {
        context.publishEvent(ApplicationReadyEvent(SpringApplication(), arrayOf(), context, Duration.ZERO))
        background.run()
    }

    @Then("the work {string} of {string} has the user's word that it has the {string} named {string}")
    fun answered(work: String, source: String, facet: String, name: String) {
        val answers = stores.source(source)!!.corrections.facetsOf(idOf(source, work))
        assertTrue(answers.any { it.facet == facet && it.name == name && it.added }, "$answers")
    }

    @Then("the work {string} of {string} has the user's word on the site's {string} {string} no more")
    fun movedAway(work: String, source: String, facet: String, value: String) {
        val answers = stores.source(source)!!.corrections.facetsOf(idOf(source, work))
        assertTrue(answers.none { it.facet == facet && it.key == value }, "$answers")
    }

    @Then("the work {string} of {string} keeps the user's word on the site's {string} {string} as it was")
    fun left(work: String, source: String, facet: String, value: String) {
        val answers = stores.source(source)!!.corrections.facetsOf(idOf(source, work))
        assertTrue(answers.any { it.facet == facet && it.key == value && it.added }, "$answers")
    }
}
