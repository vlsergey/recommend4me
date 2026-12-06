package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/** The user's words on a work's values as the site's database keeps them, by the values' keys. */
class WordSteps(private val stores: Stores) {
    private fun words(source: String, work: String, facet: String) =
        stores.source(source)!!.corrections.facetsOf(stores.source(source)!!.items.idOf(work)!!).filter {
            it.facet == facet
        }

    @Then("the user said nothing of the {string} of the work {string} of {string}")
    fun nothing(facet: String, work: String, source: String) = assertEquals(emptyList(), words(source, work, facet))

    @Then("the user's one word on the {string} of the work {string} of {string} is that it has {string}")
    fun one(facet: String, work: String, source: String, key: String) =
        assertEquals(listOf(key to true), words(source, work, facet).map { it.key to it.added })
}
