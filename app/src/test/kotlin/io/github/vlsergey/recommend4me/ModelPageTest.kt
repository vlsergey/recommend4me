package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.FacetChoice as ApiFacetChoice
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.api.model.ScorerChoice
import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired

/**
 * THE PAGE OF THE MODELS, PRESS BY PRESS: the works graded and marked interesting or not, the models of the grades and
 * of interest trained — a work marked by nothing shows the chance of its interest —; the scorers compared, of the
 * grades and of interest; the groups weighed and the parts' worth measured, each in the queue and told once done; a
 * scorer of interest chosen, an unknown one refused; a facet's method chosen and its model searched anew, an unknown
 * method refused.
 */
class ModelPageTest : TwoSitesTestBase() {
    @Autowired lateinit var models: ModelsController

    @Test
    fun `the models are trained, compared, weighed and chosen on the user's presses`() {
        (1..COUNT).forEach { k ->
            val sea = k % 2 == 0
            alpha("mp$k|Page $k|${if (sea) "sea,ships" else "land,farms"}|${if (sea) "Ships at sea" else "Farms"} $k||")
            val id = idOf("alpha", "mp$k")
            gradesController.rateItem("alpha", id, RatingRequest(if (sea) 5 else 2))
            gradesController.markInterest("alpha", id, InterestRequest(sea))
        }
        alpha("mpx|Unmarked|sea,ships|Ships at sea again||")
        model.trainModel("books")
        background.run()
        val card = items.getItem("alpha", idOf("alpha", "mpx")).body!!.summary
        assertNotNull(card.prediction, "the grade expected")
        assertNotNull(card.interestChance, "the chance of interest of a work marked by nothing")
        // The works by how far each grade is from what the model, not taught it, expected: listed
        assertTrue(items.page("books", ItemQuery(sort = ItemSort.SURPRISE)).items.isNotEmpty(), "the works by surprise")
        // The works of the age ratings from one step of the scale to another: the steps between them alone
        val rated = ApiFacetChoice(facet = AgeRating.KEY, from = AgeRating.G.key, to = AgeRating.R.key)
        assertTrue(items.page("books", ItemQuery(facets = listOf(rated))).items.isNotEmpty(), "the works rated G to R")

        // The scorers compared, of the grades and of interest
        listOf(false, true).forEach { interest ->
            assertEquals(200, model.startScorerComparison("books", interest).statusCode.value())
        }
        background.run()
        listOf(false, true).forEach { interest ->
            val compared = model.getScorerComparison("books", interest).body!!
            assertNotNull(compared.finishedAt, "the comparison of interest $interest ended")
            // Every scorer of the build measured
            assertEquals(SCORERS, compared.scorers.map { it.scorer }.toSet(), "the scorers of interest $interest")
        }
        // The model of the grades listed as trained, with the settings it tried and how long it took
        val grades = models.listModels("books").body!!.single { it.id == "grade" }
        assertTrue(grades.tried.isNotEmpty() && grades.fittedAt != null, "$grades")

        // The groups weighed and the parts' worth measured, in the queue
        assertEquals(202, model.measureWeighing("books", false).statusCode.value())
        assertEquals(202, model.measurePartWorth("books").statusCode.value())
        background.run()
        assertEquals(200, model.getWeighing("books").statusCode.value())
        assertEquals(200, model.getPartWorth("books").statusCode.value())

        // A scorer of interest chosen; an unknown one refused
        assertEquals(204, model.chooseInterestScorer("books", ScorerChoice("pairwise-logistic")).statusCode.value())
        assertThrows<Refused> { model.chooseInterestScorer("books", ScorerChoice("nope")) }
        assertNotFound(Refusal.NO_SUCH_TYPE) {
            model.chooseInterestScorer("nothing", ScorerChoice("pairwise-logistic"))
        }

        // A facet's method chosen and its model searched anew; an unknown method or facet none
        val facet = Books.TAGS.key
        val method = MethodChoice("naive-bayes-1")
        assertEquals(204, models.chooseFacetMethod("books", "alpha", facet, method).statusCode.value())
        assertNotFound(Refusal.NO_SCORER) { models.chooseFacetMethod("books", "alpha", facet, MethodChoice("nope")) }
        assertEquals(204, models.searchFacetModel("books", "alpha", facet).statusCode.value())
        assertNotFound(Refusal.NO_SUCH_SOURCE) { models.searchFacetModel("books", "nowhere", facet) }
        background.run()

        (1..COUNT).forEach {
            val id = idOf("alpha", "mp$it")
            gradesController.unrateItem("alpha", id, null)
            gradesController.unmarkInterest("alpha", id)
        }
    }

    private companion object {
        const val COUNT = 12

        /** The scorers of this build, every one a plugin of its own. */
        val SCORERS =
            setOf("pairwise-logistic", "boosted-trees", "factorization-machine", "kernel-arccos", "knn-cosine")
    }
}
