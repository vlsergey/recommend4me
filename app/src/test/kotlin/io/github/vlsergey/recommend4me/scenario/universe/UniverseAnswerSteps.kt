package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.UniverseAnswer
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.correction.UniverseAnswersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import org.springframework.http.HttpStatus

/**
 * The universes of a work are the universes of the dictionary, named by their numbers: answered on by the number of the
 * universe or found by its name, never as a value of any field; a number of no universe refused.
 */
class UniverseAnswerSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val universeAnswers: UniverseAnswersController,
    private val items: ItemsController,
) {
    /**
     * The answer on a field of any value, given and taken back, refused of the universes by its own words: a universe
     * is answered on by its number. The universe named, one the work's screen shows.
     */
    @Then("answering on the universe of the work {string} of {string} as on any field is refused, {string} too")
    fun refusedAsAnyField(work: String, source: String, name: String) {
        val id = stores.workOf(source, work)
        val shown = items.getItem(source, id).body!!.allFacets.single { it.facet == UniverseFacets.UNIVERSE }
        val key = assertNotNull(shown.propertyValues.firstOrNull { it.name == name }, "$name of $shown").key
        val answers =
            listOf(
                FacetCorrection(UniverseFacets.UNIVERSE, true, key = key),
                FacetCorrection(UniverseFacets.UNIVERSE, true, name = name),
            )
        answers.forEach { answer ->
            val refused = assertFailsWith<Refused> { corrections.correctFacet(source, id, answer) }
            assertEquals(Refusal.UNIVERSE_FIELD to HttpStatus.BAD_REQUEST, refused.refusal to refused.status)
        }
        val refused = assertFailsWith<Refused> { corrections.uncorrectFacet(source, id, UniverseFacets.UNIVERSE, key) }
        assertEquals("standard:error.universeField", refused.refusal.key)
    }

    /** Every answer on a universe of the work by a number no universe has refused, yes and no. */
    @Then("answering on the universe of the work {string} of {string} by a number of no universe is refused")
    fun refusedNoUniverse(work: String, source: String) {
        val id = stores.workOf(source, work)
        listOf(true, false).forEach { has ->
            assertNotFound(Refusal.NO_SUCH_UNIVERSE) {
                universeAnswers.answerUniverse(source, id, UniverseAnswer(has, universe = NO_UNIVERSE))
            }
        }
    }

    /** Adding to the work the universe of a name the dictionary has not refused: the dictionary's universes alone. */
    @Then("adding to the work {string} of {string} the universe named {string} is refused, no value of the dictionary")
    fun refusedName(work: String, source: String, name: String) {
        val id = stores.workOf(source, work)
        val refused =
            assertFailsWith<Refused> { universeAnswers.answerUniverse(source, id, UniverseAnswer(true, name = name)) }
        assertEquals(Refusal.NOT_IN_DICTIONARY, refused.refusal)
    }

    private companion object {
        /** A number no universe of the tests' application reaches. */
        const val NO_UNIVERSE = 999_999_999L
    }
}
