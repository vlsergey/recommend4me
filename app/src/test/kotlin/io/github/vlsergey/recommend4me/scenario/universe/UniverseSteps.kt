package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FoundUniverse
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The universes as the user finds them in a catalogue, adds them and reads their characters. */
class UniverseSteps(private val universes: UniversesController, private val entries: UniverseEntriesController) {
    /** What the last search of the universes found. */
    private var found: List<FoundUniverse> = emptyList()

    @When("the user looks for the universes named {string}")
    fun looksFor(name: String) {
        found = entries.searchUniverses(name).body!!
    }

    @Then("the universe {string} of {string} is found, named {string}")
    fun isFound(universe: String, catalogue: String, name: String) =
        assertEquals(name, found.single { it.catalogue == catalogue && it.universe == universe }.name, "$found")

    @When("the user adds the universe {string} of {string}")
    fun adds(universe: String, catalogue: String) =
        assertEquals(200, universes.addUniverse(UniverseRef(catalogue, universe)).statusCode.value())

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
}
