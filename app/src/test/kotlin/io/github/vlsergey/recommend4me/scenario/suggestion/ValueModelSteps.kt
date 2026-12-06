package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.SitePlugins.FakeCatalogue.Companion.FIGURES
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.universe.withUniverses
import java.time.Instant
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The characters and the universes of a site of its own learnt by the method the application is installed with
 * ([Plugins.DEFAULT_SUGGESTER]), as the user marks its works: every value of its own answers (#152).
 */
class ValueModelSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val models: ModelsController,
    private val universes: UniversesController,
    private val suggestions: SuggestionsController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    /** The chances the work was offered its characters with before it was fitted again, by the characters' names. */
    private var before: Map<String, Double> = emptyMap()

    /** The work fitted again on, whose chances [before] are. */
    private var noted: Pair<String, String>? = null

    /**
     * The date a field's model held its inputs as of, noted
     * ([FacetInputDates][io.github.vlsergey.recommend4me.suggestion.FacetInputDates]).
     */
    private var inputsNoted: Instant? = null

    private fun idOf(source: String, work: String): Long =
        assertNotNull(stores.source(source)?.items?.idOf(work), "$source has no work $work")

    /** A work's page: no tag, its words, the line naming its characters, its fandom ("<key>:<name>"). */
    private fun capture(source: String, work: String, line: String, fandom: String) {
        val key = fandom.lowercase()
        val body = "$work|A tale of $work||Words of $key and its people|$line||$key:$fandom"
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", body))
    }

    /** The facets of the universes of [source] learnt by the method the application is installed with. */
    private fun installedMethod(source: String) {
        FACETS.forEach { facet ->
            models.chooseFacetMethod("books", source, facet, MethodChoice(Plugins.DEFAULT_SUGGESTER))
        }
    }

    /** The universe the site's fandom [fandom] of [source] is bound to, as a value. */
    private fun universeOf(source: String, fandom: String): String {
        val ref = SiteFandomRef(source, fandom.lowercase())
        val id = stores.withUniverses().first().universes.fandoms.sites.fandomOf(ref)
        return FandomRepository.value(assertNotNull(id, "the universe of $source's fandom $fandom"))
    }

    /**
     * The values of the [facet] the work is offered with their chances, by their keys and names: those the model gives
     * the work, as the screen of the work shows them, and the candidates after them.
     */
    private fun offeredValues(source: String, work: String, facet: String): List<Triple<String, String, Double>> {
        val id = idOf(source, work)
        val given = items.getItem(source, id).body!!.allFacets.single { it.facet == facet }.propertyValues
        val candidates = suggestions.getCandidates(source, id, facet, ALL, null).body!!
        return given.filter { it.inferred == true }.map { Triple(it.key, it.name, it.chance ?: 0.0) } +
            candidates.map { Triple(it.key, it.name ?: it.key, it.chance ?: 0.0) }
    }

    /** The chances of the [facet] the work is offered, by the values' names. */
    private fun offered(source: String, work: String, facet: String): Map<String, Double> =
        offeredValues(source, work, facet).associate { it.second to it.third }

    /**
     * The saga of figures added of the catalogue, as the user adds it, and the site's fandom of it bound to it, as the
     * user binds it: its value.
     */
    private fun saga(source: String): String {
        val universe = universes.addUniverse(UniverseRef("fake", FIGURES)).body!!.value
        universes.bindSiteFandom(SiteFandomBinding(source, SAGA.lowercase(), universe))
        return universe
    }

    /** The user says the work [id] of [source] is of the [universe]. */
    private fun ofUniverse(source: String, id: Long, universe: String) {
        corrections.correctFacet(source, id, FacetCorrection(UniverseFacets.UNIVERSE, added = true, key = universe))
    }

    /**
     * [count] works of the saga of figures, the line of each naming [popular] and one of [more] other people of it
     * ("Figure 1" on), each in turn, their keys of [popular]'s first name, of the site's fandom of the saga, bound to
     * the saga of the catalogue; the user says every work is of the saga, adds to it the characters its line names and
     * says they are all.
     */
    @Given(
        "the site {string} has {int} works of the saga of figures, each line naming {string} and one of {int} more " +
            "of its people, the user adding what every line names, all named"
    )
    fun namedWorks(source: String, count: Int, popular: String, more: Int) {
        installedMethod(source)
        val prefix = popular.substringBefore(' ').lowercase()
        val lines = (1..count).associate { k -> "$prefix$k" to listOf(popular, "Figure ${k % more + 1}") }
        lines.forEach { (work, names) -> capture(source, work, names.joinToString(", "), SAGA) }
        background.run()
        val universe = saga(source)
        lines.forEach { (work, names) ->
            val id = idOf(source, work)
            ofUniverse(source, id, universe)
            names.forEach { name ->
                val answer = FacetCorrection(UniverseFacets.CHARACTERS, added = true, name = name)
                corrections.correctFacet(source, id, answer)
            }
            corrections.completeFacet(source, id, UniverseFacets.CHARACTERS)
        }
        background.run()
    }

    /** A work of the saga of figures, the user saying it is of the saga and nothing of its characters. */
    @Given("the site {string} has a work {string} of the saga of figures whose line names {string}")
    fun sagaWork(source: String, work: String, name: String) {
        capture(source, work, name, SAGA)
        background.run()
        ofUniverse(source, idOf(source, work), saga(source))
        background.run()
    }

    /** [count] works of the [fandom], the user saying each is of the universe of its fandom and of no other. */
    @Given("the site {string} has {int} works of the fandom {string}, the user saying each is of its universe alone")
    fun universeWorks(source: String, count: Int, fandom: String) {
        installedMethod(source)
        val works = (1..count).map { "${fandom.lowercase()}$it" }
        works.forEach { capture(source, it, "", fandom) }
        background.run()
        val universe = universeOf(source, fandom)
        works.forEach { work ->
            val id = idOf(source, work)
            ofUniverse(source, id, universe)
            corrections.completeFacet(source, id, UniverseFacets.UNIVERSE)
        }
        background.run()
    }

    @Given("the site {string} has a work {string} of the fandom {string} whose line names {string}")
    fun oneWork(source: String, work: String, fandom: String, name: String) {
        capture(source, work, name, fandom)
        background.run()
    }

    @Then("the work {string} of {string} is offered the character {string} above {string}")
    fun above(work: String, source: String, named: String, other: String) {
        val chances = offered(source, work, UniverseFacets.CHARACTERS)
        val a = assertNotNull(chances[named], "$named among $chances")
        val b = assertNotNull(chances[other], "$other among $chances")
        assertTrue(a > b, "$named at $a, $other at $b")
    }

    @Then("the work {string} of {string} is offered the universe of the fandom {string} below even odds")
    fun universeBelowEven(work: String, source: String, fandom: String) {
        val universe = universeOf(source, fandom)
        val offered = offeredValues(source, work, UniverseFacets.UNIVERSE)
        val chance = offered.singleOrNull { it.first == universe }?.third
        assertTrue(chance == null || chance < EVEN, "the universe of $fandom at $chance of $offered")
    }

    /** The calibration of the [facet] of the [source] kept and read: its chances are made true to the answers. */
    @Given("the calibration of the field {string} of {string} is read")
    fun calibrationRead(facet: String, source: String) {
        val kept = assertNotNull(stores.source(source)!!.suggestions.scoring(facet), "the model of $facet")
        assertNotNull(kept.calibration, "the calibration of $facet")
    }

    /** A calibration of the [facet] of the [source] kept in a format this version does not read. */
    @Then("the calibration of the field {string} of {string} is not read")
    fun calibrationNotRead(facet: String, source: String) {
        val kept = assertNotNull(stores.source(source)!!.suggestions.scoring(facet), "the model of $facet")
        assertTrue(kept.unread && kept.calibration == null, "the calibration of $facet read")
    }

    /** The date the model of the [facet] of the [source] holds its inputs as of. */
    private fun inputsOf(source: String, facet: String): Instant =
        assertNotNull(stores.source(source)!!.facetDates.of(facet)?.inputsAt, "the inputs of the model of $facet")

    @Given("the inputs of the field {string} of {string} are noted")
    fun noteInputs(facet: String, source: String) {
        inputsNoted = inputsOf(source, facet)
    }

    /** The user says the work has a character, and the background does what follows. */
    @When("the user says the work {string} of {string} has the character {string}, the background running")
    fun sayCharacter(work: String, source: String, name: String) {
        corrections.correctFacet(
            source,
            idOf(source, work),
            FacetCorrection(UniverseFacets.CHARACTERS, added = true, name = name),
        )
        background.run()
    }

    /** The model of the field not fitted since the inputs were noted: current by its dates, read not at all. */
    @Then("the inputs of the field {string} of {string} are as noted")
    fun inputsAsNoted(facet: String, source: String) = assertEquals(inputsNoted, inputsOf(source, facet))

    /** The model of the field fitted since the inputs were noted. */
    @Then("the inputs of the field {string} of {string} are later than noted")
    fun inputsLater(facet: String, source: String) {
        val noted = assertNotNull(inputsNoted, "no inputs noted")
        val now = inputsOf(source, facet)
        assertTrue(now.isAfter(noted), "the inputs of $facet as of $now, noted $noted")
    }

    @Given("the chances the work {string} of {string} is offered its characters with are noted")
    fun note(work: String, source: String) {
        noted = work to source
        before = offered(source, work, UniverseFacets.CHARACTERS)
    }

    /**
     * [times] times the user says the work [said] has the character [name] and takes it back, the background running
     * after each — the facet fitted again on the same answers every time.
     */
    @When(
        "the user says and takes back {int} times that the work {string} of {string} has the character {string}, " +
            "the background running after each"
    )
    fun sayAndTakeBack(times: Int, said: String, source: String, name: String) {
        val id = idOf(source, said)
        repeat(times) {
            val answer = FacetCorrection(UniverseFacets.CHARACTERS, added = true, name = name)
            val key = corrections.correctFacet(source, id, answer).body!!.key
            background.run()
            corrections.uncorrectFacet(source, id, UniverseFacets.CHARACTERS, key)
            background.run()
        }
    }

    @Then("the work {string} of {string} is offered its characters with the chances noted")
    fun asBefore(work: String, source: String) {
        assertEquals(work to source, noted, "the chances noted were of another work")
        val now = offered(source, work, UniverseFacets.CHARACTERS)
        assertEquals(before.keys, now.keys, "the characters offered")
        before.forEach { (name, chance) ->
            val again = now.getValue(name)
            assertTrue(abs(again - chance) < SAME, "$name at $chance before, $again now")
        }
    }

    companion object {
        /** The site of these scenarios alone: its models of its own works. */
        const val SITE = "ownsite"

        /** The site's fandom of the saga of figures. */
        private const val SAGA = "Saga of figures"

        /** The facets of the universes learnt by the method the application is installed with. */
        private val FACETS = listOf(UniverseFacets.UNIVERSE, UniverseFacets.CHARACTERS, UniverseFacets.PAIRINGS)

        /** Every value of the facet offered: no limit of a page. */
        private const val ALL = 10000

        /** Even odds. */
        private const val EVEN = 0.5

        /**
         * A chance the same as another within what a refit of the same answers moves: the suggester goes on from the
         * state fitted last a few walks a fit, its scores moving in the third digit (a character the site names 0.989
         * and 0.992 by turns); the penalty climbing a step of ten a refit (#152) moved them by tenths.
         */
        private const val SAME = 1e-2
    }
}
