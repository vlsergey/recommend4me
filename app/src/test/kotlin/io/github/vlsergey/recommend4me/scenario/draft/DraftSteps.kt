package io.github.vlsergey.recommend4me.scenario.draft

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.draft.LayerDrafting
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.EntryBindingsController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The characters and the universe drafted of a site's words by the dictionary, as the work is read — kept nowhere, the
 * layer's: a name of the site's line of friends the catalogue states as its tag of a character; drafted no more once
 * the page names it not, nor once the entry is taken off its universe; the user's word over them, a value taken away
 * staying so, a yes the user's.
 */
class DraftSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val items: ItemsController,
    private val universes: UniversesController,
    private val bindings: EntryBindingsController,
    private val added: UniverseSteps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The value [key] of the [facet] the screen of the work shows; none when the work has it not. */
    private fun valueOf(source: String, work: String, facet: String, key: String) =
        items
            .getItem(source, idOf(source, work))
            .body!!
            .allFacets
            .find { it.facet == facet }
            ?.propertyValues
            ?.find {
                it.key == key
            }

    /** The drafts of the layer the works are given now, by the works' numbers. */
    private fun drafted(source: String, works: List<String>) =
        stores.source(source)!!.let { s -> LayerDrafting.of(s, s.items.facetsOf(works.map { idOf(source, it) })) }

    /**
     * Every universe of an entry of the catalogue taken off it, as the user confirms it: nothing of the catalogue to
     * draft by — its universes share their characters.
     */
    @Given("the dictionary has no universe of an entry of {string}")
    fun noEntry(catalogue: String) =
        universes.listUniverses(null, null, null, null, null, null, 0, LIMIT).body!!.universes.forEach { u ->
            u.propertyEntries
                .filter { it.catalogue == catalogue }
                .forEach { bindings.bindUniverseEntry(UniverseEntryBinding(u.value, catalogue, it.entry, false, true)) }
        }

    /** A work's page of the site: its title, the tag "space", a line of its friends ("Space Pilot & Captain"). */
    @Given("the site {string} keeps the work {string} titled {string}, its line of friends {string}")
    fun keeps(source: String, work: String, title: String, line: String) {
        val body = "$work|$title|space|A tale of $work|$line"
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", body))
    }

    @Then("the work {string} of {string} has no character {string}")
    fun noCharacter(work: String, source: String, key: String) =
        assertNull(valueOf(source, work, UniverseFacets.CHARACTERS, key))

    @Then("the character {string} of the work {string} of {string} is not drafted")
    fun notDrafted(key: String, work: String, source: String) =
        assertNull(valueOf(source, work, UniverseFacets.CHARACTERS, key)?.draftedFrom)

    /** Drafted of the site's [name], not offered by a model; the universe added of the entry with it. */
    @Then(
        "the works {string} of {string} are drafted the character {string} and the universe {string} of {string}, " +
            "of the site's {string}"
    )
    fun draftedOf(works: String, source: String, key: String, universe: String, catalogue: String, name: String) =
        works.split(", ").forEach { work ->
            val character = assertNotNull(valueOf(source, work, UniverseFacets.CHARACTERS, key), "characters of $work")
            assertEquals(name to null, character.draftedFrom to character.inferred, work)
            val value = added.valueOf(catalogue, universe)
            assertEquals(name, valueOf(source, work, UniverseFacets.UNIVERSE, value)?.draftedFrom, "universe of $work")
        }

    @Then("the work {string} of {string} is drafted the character {string} of the site's {string}")
    fun draftedCharacter(work: String, source: String, key: String, name: String) =
        assertEquals(name, valueOf(source, work, UniverseFacets.CHARACTERS, key)?.draftedFrom)

    /** What the layer drafts of the work as it is read, of the dictionary as it is now. */
    @Then("the layer drafts the work {string} of {string} the character {string} and the universe {string} of {string}")
    fun layerDrafts(work: String, source: String, key: String, universe: String, catalogue: String) =
        assertEquals(
            setOf(UniverseFacets.CHARACTERS to key, UniverseFacets.UNIVERSE to added.valueOf(catalogue, universe)),
            drafted(source, listOf(work)).getValue(idOf(source, work)).map { it.facet to it.key }.toSet(),
        )

    @Then("the layer drafts the works {string} of {string} nothing")
    fun layerDraftsNothing(works: String, source: String) =
        assertTrue(drafted(source, works.split(", ")).values.all { it.isEmpty() })

    @Then("the work {string} of {string} is drafted of the universe {string} of {string} no more")
    fun universeGone(work: String, source: String, universe: String, catalogue: String) =
        assertNull(valueOf(source, work, UniverseFacets.UNIVERSE, added.valueOf(catalogue, universe))?.draftedFrom)

    /** The user's word over the draft: [word] "removed" or "confirmed", no more a draft. */
    @Then("the character {string} of the work {string} of {string} is shown {word}, not drafted")
    fun shown(key: String, work: String, source: String, word: String) {
        val value = assertNotNull(valueOf(source, work, UniverseFacets.CHARACTERS, key))
        assertEquals(FacetValueInfo.Corrected.valueOf(word.uppercase()) to null, value.corrected to value.draftedFrom)
    }

    companion object {
        /** The site of these scenarios: its works drafted of the dictionary alone. */
        const val SITE = "draftsite"

        /** A page of the universes holding every one of the application of the tests. */
        private const val LIMIT = 500
    }
}
