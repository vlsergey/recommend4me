package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.withUniverses
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The user's answers on the universe of a work, named by a site's fandom bound to it: said, not clear, and read. */
class UniverseAnswerSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val marking: MarkingController,
) {
    /** The universe the site's fandom [key] of [source] is bound to, as a value. */
    private fun universeOf(key: String, source: String): String {
        val id = stores.withUniverses().first().universes.fandoms.sites.fandomOf(SiteFandomRef(source, key))
        return FandomRepository.value(assertNotNull(id, "the universe of $source's fandom $key"))
    }

    private fun idOf(source: String, work: String): Long =
        assertNotNull(stores.source(source)?.items?.idOf(work), "$source has no work $work")

    @When("the user says the work {string} of {string} is of the universe of the fandom {string} of {string}")
    fun said(work: String, source: String, key: String, fandomSource: String) {
        val answer = FacetCorrection(UniverseFacet.KEY, added = true, key = universeOf(key, fandomSource))
        corrections.correctFacet(source, idOf(source, work), answer)
    }

    @When(
        "the user says it is not clear whether the work {string} of {string} is of the universe of the fandom " +
            "{string} of {string}"
    )
    fun unclear(work: String, source: String, key: String, fandomSource: String) {
        val universe = universeOf(key, fandomSource)
        marking.answerMarking(MarkAnswer(source, idOf(source, work), UniverseFacet.KEY, universe, MarkVerdict.UNKNOWN))
    }

    /** The answers on the universe of each work, as kept: the one said, and the one not clear. */
    @Then(
        "the work {string} of {string} is said of the universe of the fandom {string} of {string}, the work " +
            "{string} of {string} not clear of it"
    )
    fun answered(work: String, source: String, key: String, fandomSource: String, other: String, otherSource: String) {
        val universe = universeOf(key, fandomSource)
        val said = stores.source(source)!!.corrections.facetsOf(idOf(source, work))
        assertEquals(listOf(universe), said.filter { it.facet == UniverseFacet.KEY }.map { it.key })
        val id = idOf(otherSource, other)
        val unclear = stores.source(otherSource)!!.unknowns.ofFacet(UniverseFacet.KEY).filter { it.itemId == id }
        assertEquals(listOf(universe), unclear.map { it.key })
    }
}
