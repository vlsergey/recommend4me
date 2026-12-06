package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.api.model.ScorerChoice
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The page of the models, press by press: the works graded and marked interesting or not, the models trained — a work
 * marked by nothing shows the chance of its interest —; the scorers compared, of the grades and of interest; a scorer
 * of interest chosen, an unknown one refused; a field's method chosen and its model searched anew, an unknown one
 * refused.
 */
class ModelPageSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val grades: GradesController,
    private val items: ItemsController,
    private val model: ModelController,
    private val models: ModelsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * [count] works named [prefix] and their number, by turns of the land — graded 2, not interesting — and of the sea
     * — graded 5, interesting.
     */
    @Given(
        "the site {string} has {int} works {string}, by turns of the land graded 2 and not interesting and of the " +
            "sea graded 5 and interesting"
    )
    fun works(source: String, count: Int, prefix: String) =
        (1..count).forEach { k ->
            val sea = k % 2 == 0
            val tags = if (sea) "sea,ships" else "land,farms"
            val page = "$prefix$k|Page $k|$tags|${if (sea) "Ships at sea" else "Farms"} $k||"
            captures.capturePage(CaptureRequest("https://$source.example/work/$prefix$k", page))
            val id = idOf(source, "$prefix$k")
            grades.rateItem(source, id, RatingRequest(if (sea) SEA else LAND))
            grades.markInterest(source, id, InterestRequest(sea))
        }

    @When("the user takes back the grades and the marks of interest of the {int} works {string} of {string}")
    fun takenBack(count: Int, prefix: String, source: String) =
        (1..count).forEach {
            val id = idOf(source, "$prefix$it")
            grades.unrateItem(source, id, null)
            grades.unmarkInterest(source, id)
        }

    @Then("the card of the work {string} of {string} shows the grade expected and the chance of its interest")
    fun expected(work: String, source: String) {
        val card = items.getItem(source, idOf(source, work)).body!!.summary
        assertNotNull(card.prediction, "the grade expected")
        assertNotNull(card.interestChance, "the chance of interest of a work marked by nothing")
    }

    /** The works by how far each grade is from what the model, not taught it, expected. */
    @Then("the works of {string} by surprise are listed")
    fun bySurprise(type: String) =
        assertTrue(items.page(type, ItemQuery(sort = ItemSort.SURPRISE)).items.isNotEmpty(), "the works by surprise")

    /** The works of the age ratings from one step of the scale to another: the steps between them alone. */
    @Then("the works of {string} of the age ratings {string} to {string} are listed")
    fun rated(type: String, from: String, to: String) {
        val rated = FacetChoice(facet = AgeRating.KEY, from = from, to = to)
        assertTrue(
            items.page(type, ItemQuery(facets = listOf(rated))).items.isNotEmpty(),
            "the works rated $from to $to",
        )
    }

    @When("the user compares the scorers of the grades and of interest of {string}")
    fun compared(type: String) {
        listOf(false, true).forEach { assertEquals(200, model.startScorerComparison(type, it).statusCode.value()) }
        background.run()
    }

    @Then("every scorer {string} was measured, of the grades and of interest of {string}")
    fun measured(scorers: String, type: String) =
        listOf(false, true).forEach { interest ->
            val compared = model.getScorerComparison(type, interest).body!!
            assertNotNull(compared.finishedAt, "the comparison of interest $interest ended")
            assertEquals(scorers.split(", ").toSet(), compared.scorers.map { it.scorer }.toSet(), "of $interest")
        }

    @Then("the page of the models of {string} lists the model of the grades trained, with the settings it tried")
    fun listed(type: String) {
        val grades = models.listModels(type).body!!.single { it.id == GRADE }
        assertTrue(grades.tried.isNotEmpty() && grades.fittedAt != null, "$grades")
    }

    @Then("the weighing of the parts of {string} and their worth are shown")
    fun shown(type: String) {
        assertEquals(200, model.getWeighing(type).statusCode.value())
        assertEquals(200, model.getPartWorth(type).statusCode.value())
    }

    @Then("the model of {string} is trained, the scorer {string} among its scorers")
    fun trained(type: String, scorer: String) {
        val trained = model.getModel(type).body!!
        assertTrue(trained.trained, "trained")
        assertTrue(trained.scorers.any { it.id == scorer }, "${trained.scorers}")
    }

    @When("the user chooses the scorer {string} of the grades of {string}")
    fun gradesScorerChosen(scorer: String, type: String) =
        assertEquals(scorer, model.chooseScorer(type, ScorerChoice(scorer)).body!!.scorer)

    @Then("choosing the scorer {string} of the grades of {string} is refused")
    fun gradesScorerRefused(scorer: String, type: String) =
        assertEquals(
            Refusal.NO_SCORER,
            assertFailsWith<Refused> { model.chooseScorer(type, ScorerChoice(scorer)) }.refusal,
        )

    @Then("asking the model of {string} is refused: no such type")
    fun noModel(type: String) = assertNotFound(Refusal.NO_SUCH_TYPE) { model.getModel(type) }

    @When("the user chooses the scorer {string} of interest of {string}")
    fun scorerChosen(scorer: String, type: String) =
        assertEquals(204, model.chooseInterestScorer(type, ScorerChoice(scorer)).statusCode.value())

    @Then("choosing the scorer {string} of interest of {string} is refused")
    fun scorerRefused(scorer: String, type: String) {
        assertFailsWith<Refused> { model.chooseInterestScorer(type, ScorerChoice(scorer)) }
    }

    @Then("choosing a scorer of interest of {string} is refused: no such type")
    fun noType(type: String) =
        assertNotFound(Refusal.NO_SUCH_TYPE) { model.chooseInterestScorer(type, ScorerChoice(KNOWN_SCORER)) }

    @When("the user chooses the method {string} of the field {string} of {string}, its model searched anew")
    fun methodChosen(method: String, facet: String, source: String) {
        val type = stores.source(source)!!.type
        assertEquals(204, models.chooseFacetMethod(type, source, facet, MethodChoice(method)).statusCode.value())
        assertEquals(204, models.searchFacetModel(type, source, facet).statusCode.value())
        background.run()
    }

    @Then("choosing the method {string} of the field {string} of {string} is refused: no such method")
    fun methodRefused(method: String, facet: String, source: String) =
        assertNotFound(Refusal.NO_SCORER) {
            models.chooseFacetMethod(stores.source(source)!!.type, source, facet, MethodChoice(method))
        }

    @Then("searching anew the model of the field {string} of {string} of {string} is refused: no such source")
    fun searchRefused(facet: String, source: String, type: String) =
        assertNotFound(Refusal.NO_SUCH_SOURCE) { models.searchFacetModel(type, source, facet) }

    private companion object {
        const val SEA = 5
        const val LAND = 2

        /** The model of the grades on the page of the models. */
        const val GRADE = "grade"

        /** A scorer of interest the build has. */
        const val KNOWN_SCORER = "pairwise-logistic"
    }
}
