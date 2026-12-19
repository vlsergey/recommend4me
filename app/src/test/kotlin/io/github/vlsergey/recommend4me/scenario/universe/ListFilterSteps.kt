package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.scenario.character.characterKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * THE FILTERS OF THE LIST OF THE WORKS by the universes and the characters, as the user sets them — the filter of the
 * list runs no model: what the models gave the works is kept for it after them —, and the values a filter of the list
 * offers.
 */
class ListFilterSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val filters: FiltersController,
    private val refs: UniverseSteps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * The list of the site's works, every one graded or not, a value of a field shown alone — the works of none of its
     * values hidden too —, a row a value: the "field" ("universe", "characters", "tags"), the "value" (a universe as
     * [UniverseSteps] names it, "named <name>" from the filter, else its key), the "work" and whether the list has it
     * ("listed" yes or no).
     */
    @Then("the list of the works of {string}, a value of a field shown alone, lists:")
    fun lists(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val field = row.getValue("field")!!
            val value =
                row.getValue("value")!!.let {
                    when {
                        it.startsWith("named ") -> named(source, field, it.removePrefix("named "))
                        field == UniverseFacets.UNIVERSE -> refs.valueOrNull(it) ?: it
                        else -> stores.characterKey(field, it)
                    }
                }
            val choice = FacetChoice(field, shown = listOf(value), withoutHidden = true)
            val query = ItemQuery(view = ItemView.ALL, sources = listOf(source), facets = listOf(choice))
            val listed = listed(source, query)
            assertEquals(row.getValue("listed") == "yes", idOf(source, row.getValue("work")!!) in listed, "$row $value")
        }

    /** Select the value by the name shown to the reader. Its numeric key belongs to the current catalogue. */
    private fun named(source: String, field: String, name: String): String {
        val type = stores.typeOf(source).id
        val page = filters.listFilterValues(type, field, name, 0, FILTERED, null).body!!
        return page.propertyValues.single { it.name.equals(name, ignoreCase = true) }.key
    }

    /** Every work of the list the [query] asks of the site's type, page after page. */
    private fun listed(source: String, query: ItemQuery): Set<Long> {
        val type = stores.typeOf(source).id
        val read = HashSet<Long>()
        var offset = 0
        while (true) {
            val page = items.page(type, query.copy(offset = offset))
            read += page.items.map { it.item }
            offset = page.nextOffset ?: break
        }
        return read
    }

    /** Counted of the index of the list. */
    @Then("the list's filter of the {word} of {string} lists a value of the key {string}")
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
