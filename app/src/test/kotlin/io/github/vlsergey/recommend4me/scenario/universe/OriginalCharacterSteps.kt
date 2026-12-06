package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The characters of a work's universe to choose on its screen and on the site's page alike: the work of the universe
 * the user gave it ([OriginalSteps]), a field of its characters; the model's chances of them by the rest of the work;
 * every one of them found by its name in the field of the characters.
 */
class OriginalCharacterSteps(
    private val stores: Stores,
    private val original: OriginalSteps,
    private val items: ItemsController,
    private val pages: PagesController,
    private val suggestions: SuggestionsController,
    private val universes: UniversesController,
    private val entries: UniverseEntriesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** On the work's screen and on the site's page, the characters of that universe to choose. */
    @Then("the characters {string} of that universe are to choose for the work {string} of {string}, here and there")
    fun toChoose(names: String, work: String, source: String) {
        val characters = names.split(", ").toSet()
        val universe = original.universe!!
        val screen = items.getItem(source, idOf(source, work)).body!!.allFacets
        val page = pages.getPage("https://$source.example/work/$work").body!!.item!!.facets
        listOf("the screen" to screen, "the page" to page).forEach { (where, facets) ->
            val given = facets.single { it.facet == UniverseFacets.UNIVERSE }.propertyValues
            // The user's word: added, or confirmed of the model's that gave it already
            assertTrue(given.any { it.key == universe && it.corrected in USERS }, "$where: the universe $given")
            assertTrue(facets.any { it.facet == UniverseFacets.CHARACTERS }, "$where: no field of characters")
        }
        chances(characters, screen, source, work)
        foundOnTheScreen(characters, universe)
        foundOnThePage(characters, source, work)
    }

    /**
     * The model's chance of every character of the universe, by the rest of the work: given on the card ([screen]) or
     * offered among the candidates the line of the characters and "…" read.
     */
    private fun chances(characters: Set<String>, screen: List<ItemFacet>, source: String, work: String) {
        val given =
            screen
                .single { it.facet == UniverseFacets.CHARACTERS }
                .propertyValues
                .filter { it.key in characters && it.chance != null }
                .map { it.key }
        val offered =
            suggestions
                .getCandidates(source, idOf(source, work), UniverseFacets.CHARACTERS, null, null)
                .body!!
                .filter { it.key in characters && it.chance != null }
                .map { it.key }
        assertEquals(characters, (given + offered).toSet(), "the chances given $given, offered $offered")
    }

    /**
     * The screen's field of the characters ([io.github.vlsergey.recommend4me.universe] `CharacterField`): the work's
     * universes as the list of the universes tells them, every entry whose characters are read, its characters kept —
     * what the search of the field finds among.
     */
    private fun foundOnTheScreen(characters: Set<String>, universe: String) {
        val linked =
            universes.listUniverses(null, null, null, null, null, null, 0, LISTED).body!!.universes.single {
                it.value == universe
            }
        assertTrue(linked.characters, "the universe's characters are read")
        val found =
            linked.propertyEntries
                .flatMap { e -> entries.listCharacters(e.catalogue, e.entry).body!! }
                .filter { it.included }
        assertTrue(found.map { it.value }.containsAll(characters), "the screen's search among $found")
        assertTrue(found.any { c -> c.value == PILOT && c.names.any { "pilot" in it.lowercase() } })
    }

    /**
     * The page's field of the characters (`addField` of the extension): the candidates of the work, every one, found by
     * any of its names; a character the work is given already a chip of its own, not among the hints.
     */
    private fun foundOnThePage(characters: Set<String>, source: String, work: String) {
        val hints = suggestions.getCandidates(source, idOf(source, work), UniverseFacets.CHARACTERS, null, null).body!!
        val given =
            pages
                .getPage("https://$source.example/work/$work")
                .body!!
                .item!!
                .facets
                .single { it.facet == UniverseFacets.CHARACTERS }
                .propertyValues
                .filter { it.offered != true }
                .map { it.key }
        assertEquals(characters, (hints.map { it.key } + given).toSet().intersect(characters), "hints $hints")
        val pilot = hints.find { it.key == PILOT }
        if (pilot != null)
            assertTrue(
                (listOf(pilot.name) + pilot.names.orEmpty()).any { "pilot" in it.lowercase() },
                "the pilot by its names $pilot",
            )
    }

    private companion object {
        /** The user's word that a work has a value. */
        val USERS = setOf(FacetValueInfo.Corrected.ADDED, FacetValueInfo.Corrected.CONFIRMED)

        /** The character of the catalogue named a pilot. */
        const val PILOT = "fake:C1"

        const val LISTED = 500
    }
}
