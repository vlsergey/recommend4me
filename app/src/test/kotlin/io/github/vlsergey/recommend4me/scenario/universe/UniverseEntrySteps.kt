package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.Inclusion
import io.github.vlsergey.recommend4me.api.model.LocalName
import io.github.vlsergey.recommend4me.api.model.UniverseCharacters
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A universe made of an entry of a catalogue the user found by its button: the characters read of the entries the
 * catalogue says are in it, the statements the site asks of them kept; an entry of a class not a character's shown and
 * not kept, till the user keeps its class or itself, the words staying over the universe read again; its characters
 * read no more and again; a value to pick for any work, named by its entry; unbound from its entry, the work keeping
 * it.
 */
class UniverseEntrySteps(
    private val universes: UniversesController,
    private val entries: UniverseEntriesController,
    private val added: UniverseSteps,
    private val stores: Stores,
    private val items: ItemsController,
    private val search: SearchController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun info(universe: String, catalogue: String) =
        universes.getUniverse(added.valueOf(catalogue, universe)).body!!

    private fun character(universe: String, catalogue: String, character: String) =
        entries.listCharacters(catalogue, universe).body!!.single { it.character == character }

    /** The universe [universe] of the work, as its screen shows it; none of a work not of it. */
    private fun universeOf(work: String, source: String, universe: String, catalogue: String) =
        items
            .getItem(source, idOf(source, work))
            .body!!
            .allFacets
            .single { it.facet == UniverseFacets.UNIVERSE }
            .propertyValues
            .find { it.key == added.valueOf(catalogue, universe) }

    @Then("the universes found by {string} are the entry {string} alone")
    fun foundAlone(name: String, universe: String) =
        assertEquals(listOf(universe), entries.searchUniverses(name).body!!.map { it.universe })

    @Then("the universe {string} of {string} is of its entry alone, its characters read, {int} kept")
    fun ofEntry(universe: String, catalogue: String, kept: Int) {
        val info = info(universe, catalogue)
        assertEquals(listOf("$catalogue:$universe"), info.propertyEntries.map { it.value })
        assertEquals(true to kept, info.characters to info.characterCount)
    }

    @Then("the universes found by {string} are the entry {string} of {string} bound to the universe added of it")
    fun foundBound(name: String, universe: String, catalogue: String) =
        assertEquals(
            listOf(universe to added.valueOf(catalogue, universe)),
            entries.searchUniverses(name).body!!.map { it.universe to it.bound },
        )

    @Then("adding the universe {string} of {string} again gives the same universe")
    fun same(universe: String, catalogue: String) =
        assertEquals(
            added.valueOf(catalogue, universe),
            universes.addUniverse(UniverseRef(catalogue, universe)).body!!.value,
        )

    @Then("the character {string} of the universe {string} of {string} is named {string}")
    fun named(character: String, universe: String, catalogue: String, names: String) =
        assertEquals(names.split(", "), character(universe, catalogue, character).names)

    /** The statements the site asked of the catalogue came with the characters, and are kept. */
    @Then(
        "the character {string} of the universe {string} of {string} is kept with its statement {string}: {string}, " +
            "the universe with the property asked"
    )
    fun statements(character: String, universe: String, catalogue: String, property: String, value: String) {
        val kept = stores.type(TYPE)!!.universes.entries.characters(catalogue, universe).single { it.id == character }
        assertEquals(mapOf(property to listOf(value)), kept.properties)
        assertEquals(setOf(property), stores.type(TYPE)!!.universes.findEntry(catalogue, universe)!!.properties)
    }

    @Then("the universe {string} of {string} is said of {int} entries, its {string} not kept, of the class {string}")
    fun said(universe: String, catalogue: String, total: Int, character: String, propertyClass: String) {
        assertEquals(total, info(universe, catalogue).propertyEntries.single().total)
        val entry = character(universe, catalogue, character)
        assertEquals(false to listOf(propertyClass), entry.included to entry.classes)
    }

    @Then("the class {string} of the universe {string} of {string} is {string}, not kept, of {int} entry/entries")
    fun ofClass(propertyClass: String, universe: String, catalogue: String, name: String, count: Int) {
        val shown = entries.listUniverseClasses(catalogue, universe).body!!.single { it.propertyClass == propertyClass }
        assertEquals(Triple(name, false, count), Triple(shown.name, shown.included, shown.count))
    }

    @When("the user keeps the class {string} of the universe {string} of {string}")
    fun keepsClass(propertyClass: String, universe: String, catalogue: String) {
        entries.chooseUniverseClass(catalogue, universe, propertyClass, Inclusion(true))
    }

    @When("the user takes back the word on the class {string} of the universe {string} of {string}")
    fun classBack(propertyClass: String, universe: String, catalogue: String) {
        entries.resetUniverseClass(catalogue, universe, propertyClass)
    }

    @When("the user keeps the entry {string} of the universe {string} of {string}")
    fun keepsEntry(character: String, universe: String, catalogue: String) {
        entries.chooseUniverseEntry(catalogue, universe, character, Inclusion(true))
    }

    @When("the user leaves out the entry {string} of the universe {string} of {string}")
    fun leavesOut(character: String, universe: String, catalogue: String) {
        entries.chooseUniverseEntry(catalogue, universe, character, Inclusion(false))
    }

    @When("the user takes back the word on the entry {string} of the universe {string} of {string}")
    fun entryBack(character: String, universe: String, catalogue: String) {
        entries.resetUniverseEntry(catalogue, universe, character)
    }

    @Then("the entry {string} of the universe {string} of {string} is left out by the user's word")
    fun leftOut(character: String, universe: String, catalogue: String) =
        assertEquals(false, character(universe, catalogue, character).choice)

    @Then("the entry {string} of the universe {string} of {string} is kept")
    fun kept(character: String, universe: String, catalogue: String) =
        assertEquals(true, character(universe, catalogue, character).included)

    @Then("the universe {string} of {string} keeps {int} character(s)")
    fun keeps(universe: String, catalogue: String, count: Int) =
        assertEquals(count, info(universe, catalogue).characterCount)

    @Then("the universes like the universe {string} of {string} are other than it")
    fun likeOthers(universe: String, catalogue: String) {
        val value = added.valueOf(catalogue, universe)
        assertTrue(universes.listSimilarUniverses(value, null, null, null, SIMILAR).body!!.none { it.value == value })
    }

    @Then("the universe {string} of {string} is found by {string} to pick for a work of {string}")
    fun toPick(universe: String, catalogue: String, piece: String, source: String) =
        assertTrue(
            search.listFacetValues(source, UniverseFacets.UNIVERSE, piece, FOUND).body!!.any {
                it.key == added.valueOf(catalogue, universe)
            }
        )

    @Then("the work {string} of {string} has the universe {string} of {string} named {string}")
    fun workNamed(work: String, source: String, universe: String, catalogue: String, name: String) =
        assertEquals(name, universeOf(work, source, universe, catalogue)?.name)

    @Then("the work {string} of {string} has the universe {string} of {string}")
    fun workHas(work: String, source: String, universe: String, catalogue: String) =
        assertTrue(universeOf(work, source, universe, catalogue) != null)

    @When("the user reads the characters of the universe {string} of {string} again")
    fun charactersOn(universe: String, catalogue: String) {
        universes.chooseUniverseCharacters(UniverseCharacters(added.valueOf(catalogue, universe), true))
    }

    @Then("the universe {string} of {string} reads no characters, keeps none")
    fun readsNone(universe: String, catalogue: String) =
        assertEquals(false to 0, info(universe, catalogue).let { it.characters to it.characterCount })

    @Then("the universe {string} of {string} is of no entry, the entry's characters gone")
    fun noEntry(universe: String, catalogue: String) {
        assertEquals(emptyList(), info(universe, catalogue).propertyEntries)
        assertEquals(emptyList(), entries.listCharacters(catalogue, universe).body!!)
    }

    /** The user's own name of an entry — a character's, a universe's — over the catalogue's; blank of none. */
    @When("the user names the entry {string} of {string} {string}")
    fun namesEntry(entry: String, catalogue: String, name: String) {
        entries.nameUniverseEntry(catalogue, entry, LocalName(name))
    }

    @When("the user takes back the name of the entry {string} of {string}")
    fun unnamesEntry(entry: String, catalogue: String) {
        entries.nameUniverseEntry(catalogue, entry, LocalName(null))
    }

    @Then("the character {string} of the universe {string} of {string} is named {string} first")
    fun namedFirst(character: String, universe: String, catalogue: String, names: String) {
        val first = names.split(", ")
        assertEquals(first, character(universe, catalogue, character).names.take(first.size))
    }

    /** The universe of the entry in the list: [name] its own, [entry] the catalogue's name of its entry. */
    @Then("the universe {string} of {string} is listed named {string}, its entry {string}")
    fun listedNamed(universe: String, catalogue: String, name: String, entry: String) {
        val listed = listedOf(universe, catalogue)
        assertEquals(name to entry, listed.name to listed.propertyEntries.single().catalogueName)
    }

    @Then("the universe {string} of {string} is listed with no name of the user's for its entry")
    fun listedUnnamed(universe: String, catalogue: String) =
        assertNull(listedOf(universe, catalogue).propertyEntries.single().localName)

    private fun listedOf(universe: String, catalogue: String) =
        universes.listUniverses(null, null, null, null, null, null, 0, LISTED).body!!.universes.single { u ->
            u.propertyEntries.any { it.catalogue == catalogue && it.entry == universe }
        }

    private companion object {
        const val TYPE = "books"

        /** The universes of a page of the list, enough of the tests' own. */
        const val LISTED = 500

        /** The universes like one asked at most. */
        const val SIMILAR = 10

        /** The values found to pick. */
        const val FOUND = 10
    }
}
