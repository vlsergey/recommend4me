package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.worklist.ListRows
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The universe of a work worked out as its characters are: given when likely, else offered first; a universe of the
 * dictionary no work was named with never guessed; its universes all named, no other offered and the list keeping it
 * so, till taken back; a work whose world is ours, ours changed or its own offered no universe of another's.
 */
class UniverseGuessSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val candidates: SuggestionsController,
    private val filters: FiltersController,
    private val added: UniverseSteps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun field(work: String, source: String) =
        items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == UniverseFacets.UNIVERSE }

    private fun offered(work: String, source: String) =
        candidates.getCandidates(source, idOf(source, work), UniverseFacets.UNIVERSE, null, null).body!!.map { it.key }

    /** The universes the work shows and those offered among its candidates. */
    private fun givenOrOffered(work: String, source: String) =
        field(work, source).propertyValues.map { it.key } + offered(work, source)

    @Then("the work {string} of {string} is given the universe {string} of {string}, or offered it first")
    fun givenOrFirst(work: String, source: String, universe: String, catalogue: String) {
        val value = added.valueOf(catalogue, universe)
        val given = field(work, source).propertyValues.map { it.key }
        val offered = offered(work, source)
        assertTrue(value in given || offered.firstOrNull() == value, "given $given, offered $offered")
    }

    @Then("the work {string} of {string} is given or offered the universe {string} of {string}")
    fun either(work: String, source: String, universe: String, catalogue: String) =
        assertTrue(added.valueOf(catalogue, universe) in givenOrOffered(work, source))

    @Then("the work {string} of {string} is neither given nor offered the universe {string} of {string}")
    fun neither(work: String, source: String, universe: String, catalogue: String) =
        assertTrue(added.valueOf(catalogue, universe) !in givenOrOffered(work, source))

    @Then("the work {string} of {string} has its universes all named: {string} of {string} alone, nothing offered")
    fun allNamed(work: String, source: String, universe: String, catalogue: String) {
        val named = field(work, source)
        assertEquals(true, named.complete)
        assertEquals(
            listOf(added.valueOf(catalogue, universe)),
            named.propertyValues.filter { it.corrected != FacetValueInfo.Corrected.REMOVED }.map { it.key },
            "values ${named.propertyValues}",
        )
        assertEquals(emptyList(), offered(work, source))
    }

    @Then("the work {string} of {string} has its universes not all named")
    fun notAllNamed(work: String, source: String) = assertNull(field(work, source).complete)

    /** Its card and its filters in the list, whatever the model gave it before. */
    @Then(
        "the list keeps of the work {string} of {string}, given the universes {string} of {string}, the {string} alone"
    )
    fun listed(work: String, source: String, given: String, catalogue: String, kept: String) {
        val id = idOf(source, work)
        val model =
            mapOf(id to mapOf(UniverseFacets.UNIVERSE to given.split(", ").map { added.valueOf(catalogue, it) }))
        val listed = ListRows.facetsOf(stores.source(source)!!, listOf(id), model)
        assertEquals(listOf(added.valueOf(catalogue, kept)), listed[UniverseFacet.KEY]?.get(id))
    }

    @Then("the universes offered to the work {string} of {string} are none")
    fun noneOffered(work: String, source: String) = assertEquals(emptyList(), offered(work, source))

    /** Counted of the index of the list. */
    @Then("the filter of the {string} of {string} lists a value of the key {string}")
    fun filterKeyed(facet: String, type: String, nameKey: String) =
        assertTrue(
            filters.listFilterValues(type, facet, null, 0, FILTERED, null).body!!.propertyValues.any {
                it.nameKey == nameKey
            }
        )

    private companion object {
        /** The values of a filter listed at once. */
        const val FILTERED = 50
    }
}
