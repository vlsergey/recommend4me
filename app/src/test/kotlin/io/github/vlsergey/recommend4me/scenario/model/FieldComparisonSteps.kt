package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetComparison
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every method of a field measured side by side on the works the user answered the field on, of a site of their own
 * ([SITE]): the comparison begun at once and answered as it is, every method waiting; the queue measures each, and the
 * comparison ends with every method's quality or its failure. The answers of the scenario taken back after it.
 */
class FieldComparisonSteps(
    private val siteWorks: SiteWorkSteps,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val models: ModelsController,
    private val stores: Stores,
    private val background: HeldBackground,
) {
    /** The methods of the comparison as it was begun. */
    private var begun: FacetComparison? = null

    /** The answers the scenario made: the site, the work's number, the facet, the value — taken back after it. */
    private val answered = ArrayList<Answer>()

    private data class Answer(val source: String, val id: Long, val facet: String, val key: String)

    private fun typeOf(source: String): String = stores.source(source)!!.type

    private fun comparison(facet: String, source: String) =
        models.getFacetComparison(typeOf(source), source, facet).body!!

    /**
     * [count] works, the even ones of the site's tags [even], the odd of [odd], each list comma-separated; each said by
     * the user to have its first tag.
     */
    @Given("the site {string} has {int} works by turns of the tags {string} and {string}, each said to have its first")
    fun works(source: String, count: Int, even: String, odd: String) {
        (1..count).forEach { k ->
            val tags = if (k % 2 == 0) even else odd
            val annotation = "${tags.substringBefore(",")} $k"
            siteWorks.send(
                source,
                mapOf("work" to "cmp$k", "title" to "Tide $k", "tags" to tags, "annotation" to annotation),
            )
        }
        background.run()
        val items = stores.source(source)!!.items
        val bindings = stores.typeOf(source).tags
        (1..count).forEach { k ->
            val first = (if (k % 2 == 0) even else odd).substringBefore(",")
            val key = TagRepository.key(bindings.bindingsOf(source, listOf(first)).getValue(first))
            val id = items.idOf("cmp$k")!!
            corrections.correctFacet(source, id, FacetCorrection(TAGS, added = true, key = key))
            answered += Answer(source, id, TAGS, key)
        }
    }

    @When("the user begins comparing the methods of the field {string} of {string}")
    fun begins(facet: String, source: String) {
        begun = models.startFacetComparison(typeOf(source), source, facet).body!!
    }

    @Then("the comparison is under way, every method waiting")
    fun underWay() {
        val comparison = begun!!
        assertNull(comparison.finishedAt)
        assertTrue(comparison.methods.isNotEmpty())
        assertTrue(comparison.methods.all { it.state == MethodQuality.State.WAITING }, "${comparison.methods}")
    }

    /** The comparison ended: the methods it was begun with, each measured or failed telling why. */
    @Then("the comparison of the field {string} of {string} ended on {int} works, every method measured or failed")
    fun ended(facet: String, source: String, works: Int) {
        val comparison = comparison(facet, source)
        assertNotNull(comparison.finishedAt)
        assertEquals(begun!!.methods.map { it.method }, comparison.methods.map { it.method })
        comparison.methods.forEach { m ->
            assertTrue(m.state == MethodQuality.State.DONE || m.state == MethodQuality.State.FAILED, m.method)
            if (m.state == MethodQuality.State.FAILED) assertNotNull(m.error, m.method)
        }
        assertEquals(works, comparison.items)
    }

    @Then("the methods {string} of the field {string} of {string} are measured, each with its quality and its time")
    fun measured(methods: String, facet: String, source: String) {
        val comparison = comparison(facet, source)
        methods.split(", ").forEach { method ->
            val m = comparison.methods.single { it.method == method }
            assertEquals(MethodQuality.State.DONE, m.state, method)
            assertNotNull(m.quality, method)
            assertNotNull(m.millis, method)
        }
    }

    @After
    fun takenBack() {
        answered.forEach { corrections.uncorrectFacet(it.source, it.id, it.facet, it.key) }
        answered.clear()
    }

    companion object {
        /** The site of the scenario: the works a field is compared on are its own alone. */
        const val SITE = "comparesite"

        private const val TAGS = "tags"
    }
}
