package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.FoundUniverse
import io.github.vlsergey.recommend4me.api.model.UniverseCharacters
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.api.model.UniverseKeyRef
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.EntryBindingsController
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The universes as the user finds them in a catalogue, adds them, reads their characters and takes one off its entry,
 * the entry going as the user confirmed it.
 */
class UniverseSteps(
    private val universes: UniversesController,
    private val entries: UniverseEntriesController,
    private val corrections: CorrectionsController,
    private val background: HeldBackground,
    private val stores: Stores,
    private val bindings: EntryBindingsController,
) {
    /** What the last search of the universes found. */
    private var found: List<FoundUniverse> = emptyList()

    /** The universe each entry was added as: catalogue and entry to the universe's value. */
    private val added = HashMap<Pair<String, String>, String>()

    /** The value of the universe the entry [universe] of the [catalogue] was added as. */
    fun valueOf(catalogue: String, universe: String) = added.getValue(catalogue to universe)

    @When("the user looks for the universes named {string}")
    fun looksFor(name: String) {
        found = entries.searchUniverses(name).body!!
    }

    @Then("the universe {string} of {string} is found, named {string}")
    fun isFound(universe: String, catalogue: String, name: String) =
        assertEquals(name, found.single { it.catalogue == catalogue && it.universe == universe }.name, "$found")

    @When("the user adds the universe {string} of {string}")
    fun adds(universe: String, catalogue: String) {
        added[catalogue to universe] = universes.addUniverse(UniverseRef(catalogue, universe)).body!!.value
    }

    /** The user says the work is of the universe the entry [universe] of the [catalogue] was added as. */
    @When("the user says the work {string} of {string} is of the universe {string} of {string}")
    fun workOf(work: String, source: String, universe: String, catalogue: String) {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        val answer = FacetCorrection(UniverseFacets.UNIVERSE, added = true, key = added.getValue(catalogue to universe))
        corrections.correctFacet(source, id, answer)
        background.run()
    }

    /** The characters of the universe added of the entry read no more: its entry alone read of the catalogue anew. */
    @When("the user reads the characters of the universe {string} of {string} no more")
    fun charactersOff(universe: String, catalogue: String) {
        val value = added.getValue(catalogue to universe)
        assertEquals(false, universes.chooseUniverseCharacters(UniverseCharacters(value, false)).body!!.characters)
    }

    @When("the user asks for the universe {string} of {string} anew")
    fun anew(universe: String, catalogue: String) =
        assertEquals(
            200,
            universes.refreshUniverse(UniverseKeyRef(added.getValue(catalogue to universe))).statusCode.value(),
        )

    /** The list of the universes bound to an entry of a catalogue, of no site's fandom, holds the universe added. */
    @Then(
        "the universes bound to a catalogue's entry, of no fandom of {string}, list the universe {string} of {string}"
    )
    fun listedBound(site: String, universe: String, catalogue: String) {
        val value = added.getValue(catalogue to universe)
        val page = universes.listUniverses(null, null, null, true, null, listOf(site), 0, LIMIT).body!!
        assertTrue(page.universes.any { it.value == value }, "${page.universes.map { it.value }}")
        val ofSite = universes.listUniverses(null, null, null, null, listOf(site), null, 0, LIMIT).body!!
        assertTrue(ofSite.universes.none { it.value == value }, "of $site: ${ofSite.universes.map { it.value }}")
    }

    /** A universe of no value the dictionary has: none (404). */
    @Then("the universe {string} is none of the dictionary")
    fun none(value: String) {
        val refused = assertFailsWith<Refused> { universes.getUniverse(value) }
        assertEquals(Refusal.NO_SUCH_UNIVERSE, refused.refusal)
    }

    /** The catalogue does not answer of the universe: not added, the user told the catalogue is silent (502). */
    @Then("adding the universe {string} of {string} is refused, the catalogue silent")
    fun refusedSilent(universe: String, catalogue: String) {
        val refused = assertFailsWith<Refused> { universes.addUniverse(UniverseRef(catalogue, universe)) }
        assertEquals(Refusal.CATALOGUE_SILENT, refused.refusal)
    }

    @Then("the universe {string} of {string} has the character {string}")
    fun hasCharacter(universe: String, catalogue: String, name: String) {
        val characters = entries.listCharacters(catalogue, universe).body!!
        assertTrue(characters.any { name in it.names }, "${characters.map { it.names }}")
    }

    /**
     * Taking the universe added of the entry off it — its last — refused unconfirmed; the user is told first what it
     * takes: the characters no other entry has, the answers on them and their pairings, and their works.
     */
    @Then(
        "taking the universe {string} of {string} off its entry is refused unconfirmed, told to take {int} " +
            "character(s), {int} answer(s) of {int} work(s), {int} character(s) staying"
    )
    fun removalTold(universe: String, catalogue: String, characters: Int, answers: Int, works: Int, staying: Int) {
        val value = added.getValue(catalogue to universe)
        val told = bindings.getUniverseEntryRemoval(value, catalogue, universe).body!!
        assertEquals(
            listOf(true, characters, answers, works, staying),
            listOf(told.removed, told.characters, told.answers, told.works, told.elsewhere),
            "$told",
        )
        val refused =
            assertFailsWith<Refused> {
                bindings.bindUniverseEntry(UniverseEntryBinding(value, catalogue, universe, false, false))
            }
        assertEquals(Refusal.ENTRY_REMOVAL_UNCONFIRMED, refused.refusal)
    }

    @When("the user takes the universe {string} of {string} off its entry, confirmed")
    fun takenOff(universe: String, catalogue: String) {
        bindings.bindUniverseEntry(
            UniverseEntryBinding(added.getValue(catalogue to universe), catalogue, universe, false, true)
        )
    }

    /** The entry gone from the dictionary with its characters, and the work's answers on the character [character]. */
    @Then(
        "the entry {string} of {string} is gone with its characters, the work {string} of {string} answered on " +
            "{string} no more"
    )
    fun gone(universe: String, catalogue: String, work: String, source: String, character: String) {
        assertEquals(emptyList(), entries.listCharacters(catalogue, universe).body!!.map { it.character })
        val store = stores.source(source)!!
        val id = store.items.idOf(work)!!
        val value = UniverseFacet.valueOf(catalogue, character)
        assertEquals(emptyList(), store.corrections.facetsOf(id).filter { value in it.key }.map { it.key })
        assertEquals(
            emptyList(),
            store.unknowns.ofFacet(UniverseFacets.PAIRINGS).filter { it.itemId == id && value in it.key },
        )
    }

    private companion object {
        /** The universes of a page of the list, enough of the tests' own. */
        const val LIMIT = 500
    }
}
