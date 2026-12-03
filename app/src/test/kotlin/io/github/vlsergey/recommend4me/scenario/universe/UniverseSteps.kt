package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FoundUniverse
import io.github.vlsergey.recommend4me.api.model.UniverseCharacters
import io.github.vlsergey.recommend4me.api.model.UniverseKeyRef
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.scenario.correction.ValueSteps
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The universes as the user finds them in a catalogue, adds them and reads their characters. */
class UniverseSteps(
    private val universes: UniversesController,
    private val entries: UniverseEntriesController,
    private val values: ValueSteps,
) {
    /** What the last search of the universes found. */
    private var found: List<FoundUniverse> = emptyList()

    /** The universe each entry was added as: catalogue and entry to the universe's value. */
    private val added = HashMap<Pair<String, String>, String>()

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
    fun workOf(work: String, source: String, universe: String, catalogue: String) =
        values.says(work, source, UniverseFacets.UNIVERSE, added.getValue(catalogue to universe))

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

    private companion object {
        /** The universes of a page of the list, enough of the tests' own. */
        const val LIMIT = 500
    }
}
