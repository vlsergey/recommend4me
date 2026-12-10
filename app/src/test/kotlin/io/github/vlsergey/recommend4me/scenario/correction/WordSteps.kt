package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.scenario.character.characterRef
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/**
 * The user's words on a work's values as the screen of the work shows them, by the values' keys — a character by its
 * entry or the name the user gave it ([characterRef]).
 */
class WordSteps(private val stores: Stores, private val items: ItemsController) {
    /** The values of the [facet] the screen of the work shows answered by the user: key to whether it has it. */
    private fun words(source: String, work: String, facet: String): List<Pair<String, Boolean>> {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        return items
            .getItem(source, id)
            .body!!
            .allFacets
            .filter { it.facet == facet }
            .flatMap { it.propertyValues }
            .mapNotNull { v ->
                v.corrected?.let { stores.characterRef(facet, v.key) to (it != FacetValueInfo.Corrected.REMOVED) }
            }
    }

    @Then("the user said nothing of the {string} of the work {string} of {string}")
    fun nothing(facet: String, work: String, source: String) = assertEquals(emptyList(), words(source, work, facet))

    @Then("the user's one word on the {string} of the work {string} of {string} is that it has {string}")
    fun one(facet: String, work: String, source: String, key: String) =
        assertEquals(listOf(key to true), words(source, work, facet))
}
