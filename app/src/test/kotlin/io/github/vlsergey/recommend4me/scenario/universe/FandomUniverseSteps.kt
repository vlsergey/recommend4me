package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.api.model.UniverseName
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.api.model.UniverseRelationRequest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The universes of a site's fandoms as the user shapes them: the works of a fandom drafted its universe, named by it; a
 * universe merged into another listed no more, its works drafted, listed and said of the other; a site's fandom taken
 * out to a universe of its own, named at once, or down under the one it leaves; a universe put under another, a loop
 * refused; a universe named by the user over the site's name, told by what the site says each fandom is of.
 */
class FandomUniverseSteps(
    private val stores: Stores,
    private val universes: UniversesController,
    private val items: ItemsController,
    private val fandoms: FandomSteps,
    private val indexing: ListIndexing,
    private val indexes: ListIndexes,
) {
    /** The universe a site's fandom was taken out to last. */
    private var takenOut: String? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The universes of the work as its screen shows them, by their values. */
    private fun universesOf(work: String, source: String) =
        items
            .getItem(source, idOf(source, work))
            .body!!
            .allFacets
            .find { it.facet == UniverseFacets.UNIVERSE }
            ?.propertyValues
            .orEmpty()
            .associateBy { it.key }

    private fun page(query: String? = null, values: List<String>? = null) =
        universes.listUniverses(query, values, null, null, null, null, 0, LISTED).body!!

    private fun info(value: String) = universes.getUniverse(value).body!!

    private fun taken() = assertNotNull(takenOut, "a universe taken out")

    /** What the user says the universe [other] is to [universe], as the screen of a universe says it. */
    private fun relate(universe: String, other: String, relation: UniverseRelation) =
        universes.relateUniverses(UniverseRelationRequest(universe, other, relation))

    @Then("the universe of the fandom {string} of {string} is not that of its fandom {string}")
    fun apart(key: String, source: String, other: String) =
        assertNotEquals(fandoms.universeOf(other, source), fandoms.universeOf(key, source))

    @Then("the work {string} of {string} is drafted the universe of the fandom {string} by {string}")
    fun drafted(work: String, source: String, key: String, by: String) =
        assertEquals(by, universesOf(work, source)[fandoms.universeOf(key, source)]?.draftedFrom)

    /** Drafted of the dictionary as it is, never naming a universe that is no more. */
    @Then(
        "the work {string} of {string} is drafted the universe of the fandom {string} by {string}, not the one merged"
    )
    fun draftedNotMerged(work: String, source: String, key: String, by: String) {
        drafted(work, source, key, by)
        assertNull(universesOf(work, source)[fandoms.mergedAway])
    }

    @Then("the work {string} of {string} is drafted no universe")
    fun draftedNone(work: String, source: String) =
        assertTrue(universesOf(work, source).values.none { it.draftedFrom != null })

    @Then("the universe of the fandom {string} of {string} is named {string}")
    fun named(key: String, source: String, name: String) =
        assertEquals(name, info(fandoms.universeOf(key, source)).name)

    @Then("the universe merged is listed no more")
    fun mergedGone() = assertTrue(page().universes.none { it.value == fandoms.mergedAway })

    @Then("the universe of the fandom {string} of {string} is of its fandoms {string}")
    fun ofFandoms(key: String, source: String, keys: String) =
        assertEquals(
            keys.split(", ").map { source to it }.toSet(),
            info(fandoms.universeOf(key, source)).sites.map { it.source to it.key }.toSet(),
        )

    /** The work's document of the list, written anew of what changed, of the universe of the fandom alone. */
    @Then("the work {string} of {string} is listed of the universe of the fandom {string}, not of the one merged")
    fun listed(work: String, source: String, key: String) {
        val type = stores.typeOf(source).id
        inBackground { indexing.writeWaiting(type) }
        val item = ItemKey(source, idOf(source, work))
        val listed = ListFacetValues.of(indexes.of(type), listOf(item))[item]?.get(UniverseFacet.KEY).orEmpty()
        assertTrue(fandoms.universeOf(key, source) in listed && fandoms.mergedAway !in listed, "$work: $listed")
    }

    @Then("the work {string} of {string} is said of the universe of the fandom {string}")
    fun said(work: String, source: String, key: String) {
        val said = stores.source(source)!!.corrections.facetsOf(idOf(source, work))
        assertTrue(
            said.any { it.facet == UniverseFacets.UNIVERSE && it.key == fandoms.universeOf(key, source) },
            "$said",
        )
    }

    @When("the user takes the fandom {string} of {string} out to a universe of its own")
    fun takesOut(key: String, source: String) {
        val was = fandoms.universeOf(key, source)
        takenOut = universes.bindSiteFandom(SiteFandomBinding(source, key)).body!!.value
        assertNotEquals(was, takenOut)
    }

    /** Shown by the fandom's name at once — on its page and in the list —, not by its id till the queue names it. */
    @Then(
        "the universe taken out is named {string} at once, in the list too, found by a piece of its name and its value"
    )
    fun takenNamed(name: String) {
        val universe = taken()
        assertEquals(name, info(universe).name)
        assertEquals(name, page().universes.single { it.value == universe }.name)
        // A page chosen in the database
        assertTrue(page(query = name.drop(1).uppercase()).universes.any { it.value == universe })
        val one = page(values = listOf(universe))
        assertEquals(listOf(universe) to 1, one.universes.map { it.value } to one.total)
    }

    @When("the user puts the universe taken out under the universe of the fandom {string} of {string}")
    fun takenUnder(key: String, source: String) {
        relate(fandoms.universeOf(key, source), taken(), UniverseRelation.CHILD)
    }

    @When("the user puts the universe of the fandom {string} of {string} under the universe taken out")
    fun underTaken(key: String, source: String) {
        relate(taken(), fandoms.universeOf(key, source), UniverseRelation.CHILD)
    }

    @Then("the universe taken out is under the universe of the fandom {string} of {string} alone")
    fun takenIsUnder(key: String, source: String) =
        assertEquals(listOf(fandoms.universeOf(key, source)), info(taken()).parents)

    @Then("the universe taken out is above the universe of the fandom {string} of {string}, under none")
    fun takenIsAbove(key: String, source: String) =
        assertEquals(
            listOf(fandoms.universeOf(key, source)) to emptyList<String>(),
            info(taken()).let { it.children to it.parents },
        )

    @Then("the work {string} of {string} is drafted the universe taken out and has the universe of the fandom {string}")
    fun draftedTaken(work: String, source: String, key: String) {
        val shown = universesOf(work, source)
        assertNotNull(shown[taken()]?.draftedFrom, "$shown")
        assertNotNull(shown[fandoms.universeOf(key, source)], "$shown")
    }

    /** Put down: a universe of its own under the one it leaves. */
    @When("the user takes the fandom {string} of {string} down to a universe of its own")
    fun takesDown(key: String, source: String) {
        universes.bindSiteFandom(SiteFandomBinding(source, key, under = true))
    }

    @Then("the universe of the fandom {string} of {string} is under the universe of the fandom {string}")
    fun under(key: String, source: String, above: String) =
        assertEquals(listOf(fandoms.universeOf(above, source)), info(fandoms.universeOf(key, source)).parents)

    /** One under a universe of its own descendants: a loop. */
    @Then("putting the universe taken out under the universe of the fandom {string} of {string} is refused: {string}")
    fun loop(key: String, source: String, code: String) {
        val refused =
            assertFailsWith<Refused> { relate(fandoms.universeOf(key, source), taken(), UniverseRelation.CHILD) }
        assertEquals(code, refused.refusal.code)
    }

    @When("the user names the universe of the fandom {string} of {string} {string}")
    fun names(key: String, source: String, name: String) {
        universes.nameUniverse(UniverseName(fandoms.universeOf(key, source), name))
    }

    @When("the user takes back the name of the universe of the fandom {string} of {string}")
    fun unnames(key: String, source: String) {
        universes.nameUniverse(UniverseName(fandoms.universeOf(key, source), null))
    }

    /** The site's page of its fandom says what it is of; [text] blank of a page that says nothing. */
    @When("the site {string} describes its fandom {string} as {string}")
    fun describes(source: String, key: String, text: String) =
        stores.source(source)!!.items.describeFacetValues(FANDOM, mapOf(key to text))

    @Then("the universe of the fandom {string} of {string} tells its fandom {string} {string}, its {string} nothing")
    fun described(key: String, source: String, told: String, text: String, silent: String) {
        val said = info(fandoms.universeOf(key, source)).sites.associate { it.key to it.description }
        assertEquals(text, said[told])
        assertNull(said[silent])
    }

    private companion object {
        const val FANDOM = "fandom"

        /** The universes of a page of the list, enough of the tests' own. */
        const val LISTED = 500
    }
}
