package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.api.model.UniverseRelationRequest
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomLikenessController
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.universe.withUniverses
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The sites' fandoms as universes: a work of a fandom sent, the universes of two fandoms merged and told apart, the
 * universes alike one, the works of a fandom counted; the likeness of the fandoms' names on the page of the models of
 * the type keeping the universes, the ways a site's fandom is read compared there and one chosen — the one chosen
 * before chosen back after the scenario.
 */
class FandomSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val universes: UniversesController,
    private val likeness: FandomLikenessController,
    private val models: ModelsController,
    private val background: HeldBackground,
) {
    /** The way a site's fandom was read before the scenario chose one: what it chooses back. */
    private var before: String? = null

    /** The universe the last merge took into another: no more. */
    var mergedAway: String? = null
        private set

    /** The type keeping the universes, whose page of the models shows the likeness of the fandoms' names. */
    private fun keeper(): String = stores.withUniverses().first().type.id

    /** The universe the site's fandom [key] of [source] is bound to, as a value. */
    fun universeOf(key: String, source: String): String {
        val id = stores.withUniverses().first().universes.fandoms.sites.fandomOf(SiteFandomRef(source, key))
        return FandomRepository.value(assertNotNull(id, "the universe of $source's fandom $key"))
    }

    private fun shown(): ModelState = models.listModels(keeper()).body!!.single { it.kind == ModelState.Kind.FANDOMS }

    @Given("the extension sends the work {string} of {string} of the fandom {string} named {string}")
    fun sent(work: String, source: String, key: String, name: String) {
        val page = "$work|A tale of $work||A tale of $name|||$key:$name"
        val sent = captures.capturePage(CaptureRequest("https://$source.example/work/$work", page))
        assertEquals(200, sent.statusCode.value())
    }

    @When(
        "the user tells the universe of the fandom {string} of {string} apart from the universe of the fandom " +
            "{string} of {string}"
    )
    fun toldApart(key: String, source: String, otherKey: String, otherSource: String) =
        related(universeOf(key, source), universeOf(otherKey, otherSource), UniverseRelation.DIFFERENT)

    @When(
        "the user merges the universe of the fandom {string} of {string} into the universe of the fandom {string} of " +
            "{string}"
    )
    fun merged(key: String, source: String, intoKey: String, intoSource: String) {
        mergedAway = universeOf(key, source)
        related(universeOf(intoKey, intoSource), universeOf(key, source), UniverseRelation.MERGED)
    }

    /** What the user says the universe [other] is to [universe], as the screen of a universe says it. */
    private fun related(universe: String, other: String, relation: UniverseRelation) =
        assertEquals(
            universe,
            universes.relateUniverses(UniverseRelationRequest(universe, other, relation)).body!!.value,
        )

    @Then("the universe of the fandom {string} of {string} is of the fandom {string} of {string} too")
    fun ofFandoms(key: String, source: String, otherKey: String, otherSource: String) {
        val sites = universes.getUniverse(universeOf(key, source)).body!!.sites.map { it.source to it.key }.toSet()
        assertEquals(setOf(source to key, otherSource to otherKey), sites)
    }

    @Then("the universe of the fandom {string} of {string} is of that fandom alone")
    fun ofFandomAlone(key: String, source: String) {
        val sites = universes.getUniverse(universeOf(key, source)).body!!.sites.map { it.source to it.key }.toSet()
        assertEquals(setOf(source to key), sites)
    }

    /** The user lets go of a site's fandom no work has, on the screen of its universe: the universe stays. */
    @When("the user lets go of the fandom {string} of {string}")
    fun letGo(key: String, source: String) {
        val was = universeOf(key, source)
        assertEquals(was, universes.letGoSiteFandom(source, key).body!!.value)
        assertNull(stores.withUniverses().first().universes.fandoms.sites.fandomOf(SiteFandomRef(source, key)))
    }

    @Then("letting go of the fandom {string} of {string} is refused: {string}")
    fun letGoRefused(key: String, source: String, code: String) {
        val refused = assertFailsWith<Refused> { universes.letGoSiteFandom(source, key) }
        assertEquals(code, refused.refusal.code, "${refused.message}")
        universeOf(key, source)
    }

    /** The works of a site's fandom, as the screen of its universe tells them: counted in the background, and kept. */
    @Then("the universe of the fandom {string} of {string} counts {int} work(s) of it")
    fun counted(key: String, source: String, works: Int) {
        val sites = universes.getUniverse(universeOf(key, source)).body!!.sites
        assertEquals(works, sites.single { it.source == source && it.key == key }.works, "$sites")
    }

    @Then(
        "the universes alike the universe of the fandom {string} of {string} list the universe of the fandom " +
            "{string} of {string}, said different"
    )
    fun alikeDifferent(key: String, source: String, otherKey: String, otherSource: String) {
        val other = universeOf(otherKey, otherSource)
        val alike = universes.listSimilarUniverses(universeOf(key, source), null, null, null, MOST).body!!
        assertEquals(UniverseRelation.DIFFERENT, alike.single { it.value == other }.relation, "$alike")
    }

    @Then("the page of the models shows the likeness of the fandoms' names learnt")
    fun learnt() {
        val state = shown()
        assertNotNull(state.fittedAt, "$state")
        assertTrue((state.items ?: 0) > 0, "learnt of the universes of two names and more: $state")
    }

    @When("the user compares the ways a site's fandom is read")
    fun compared() {
        assertNull(likeness.startFandomWayComparison(keeper()).body!!.finishedAt, "compared in the queue")
        background.run()
    }

    /** Every way found where the other fandom of a universe of two stands: a share found first, the mean 1/rank. */
    @Then("every way found the universes the user made")
    fun found() {
        val compared = likeness.getFandomWayComparison(keeper()).body!!
        assertNull(compared.error)
        assertNotNull(compared.finishedAt)
        val ways = compared.ways
        assertTrue(ways.isNotEmpty() && ways.all { it.first != null && it.reciprocal != null }, "$compared")
    }

    @When("the user chooses the way {string} a site's fandom is read")
    fun chosen(way: String) {
        before = before ?: shown().method
        assertEquals(204, likeness.chooseFandomWay(keeper(), MethodChoice(way)).statusCode.value())
        assertEquals(way, shown().method)
    }

    @After
    fun chosenBack() {
        val way = before ?: return
        likeness.chooseFandomWay(keeper(), MethodChoice(way))
        before = null
    }

    private companion object {
        /** The universes alike one asked at most: every one of the tests' data. */
        const val MOST = 500
    }
}
