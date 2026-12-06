package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.SearchController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The filters of a content type and their values as the list offers them: a page at a time, the most works first, then
 * by the key; of a name holding a line, any case; the values a choice names told besides wherever they stand; a scale
 * every value of it in its order. And the values of a site's field to add to a work: the most used first, of a piece
 * typed of a name or a key holding it.
 */
class FilterValueSteps(private val filters: FiltersController, private val search: SearchController) {
    private fun values(type: String, filter: String, query: String?, offset: Int, limit: Int, asked: List<String>?) =
        filters.listFilterValues(type, filter, query, offset, limit, asked).body!!

    @Then("the filters of {string} include {string}")
    fun include(type: String, ids: String) {
        val listed = filters.listFacets(type).body!!.map { it.id }
        assertTrue(listed.containsAll(ids.split(", ")), "$listed")
    }

    /** A scale: its values in their order, a value no work has too. */
    @Then("the filter {string} of {string} is a scale of {string}")
    fun scale(filter: String, type: String, steps: String) {
        assertEquals(true, filters.listFacets(type).body!!.single { it.id == filter }.ordered)
        assertEquals(steps.split(", "), values(type, filter, null, 0, LIMIT, null).propertyValues.map { it.key })
    }

    @Then("the values of the filter {string} of {string} from {int}, {int} of them, are {string} of {int}")
    fun paged(filter: String, type: String, offset: Int, limit: Int, keys: String, total: Int) {
        val page = values(type, filter, null, offset, limit, null)
        assertEquals(keys.split(", ") to total, page.propertyValues.map { it.key } to page.total)
    }

    /** The values found by a piece of their names, the value [asked] told besides. */
    @Then(
        "the values of the filter {string} of {string} found by {string}, {string} asked besides, are {string} of " +
            "{int} work(s), {string} told asked"
    )
    fun found(filter: String, type: String, piece: String, asked: String, key: String, works: Int, told: String) {
        val found = values(type, filter, piece, 0, LIMIT, listOf(asked))
        assertEquals(listOf(key to works), found.propertyValues.map { it.key to it.items })
        assertEquals(1, found.total)
        assertEquals(listOf(told), found.asked!!.map { it.key })
    }

    @Then("the values of the field {string} of {string} to add begin with {string}")
    fun toAddFirst(facet: String, source: String, key: String) =
        assertEquals(key, search.listFacetValues(source, facet, null, 2).body!!.first().key)

    @Then("the values of the field {string} of {string} to add found by {string} are {string} of {int} work(s)")
    fun toAddFound(facet: String, source: String, piece: String, key: String, works: Int) =
        assertEquals(
            listOf(key to works),
            search.listFacetValues(source, facet, piece, LIMIT).body!!.map { it.key to it.items },
        )

    private companion object {
        /** A page holding every value of a filter of the scenario. */
        const val LIMIT = 50
    }
}
