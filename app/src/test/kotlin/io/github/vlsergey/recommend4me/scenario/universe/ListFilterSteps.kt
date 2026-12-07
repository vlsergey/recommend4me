package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import io.github.vlsergey.recommend4me.worklist.ListModelValues
import io.github.vlsergey.recommend4me.worklist.ListRows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * THE FILTERS OF THE LIST OF THE WORKS by the universes and the characters, as the index of the list keeps them — the
 * filter of the list runs no model —, and the values a filter of the list offers.
 */
class ListFilterSteps(
    private val stores: Stores,
    private val indexes: ListIndexes,
    private val indexing: ListIndexing,
    private val filters: FiltersController,
    private val refs: UniverseSteps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * The values the list's filters hold the work by, a row a field: "universe", the index written anew of what
     * changed; "characters the model gives", kept of the models; "universe, the model giving "<universes>"", its row of
     * the list whatever the model gave it. The universes named as [UniverseSteps] names them.
     */
    @Then("the list's filters hold the work {string} of {string} by:")
    fun hold(work: String, source: String, rows: DataTable) =
        rows.asLists().drop(1).forEach { (field, values) ->
            val id = idOf(source, work)
            val held =
                when {
                    field == UniverseFacets.UNIVERSE -> indexed(source, id)
                    field == "characters the model gives" -> modelValues(source, id)
                    GIVING.matches(field!!) -> withModel(source, id, GIVING.matchEntire(field)!!.groupValues[1])
                    else -> error("no filter \"$field\" of the list")
                }
            val wanted = values.orEmpty().split(", ").map { if (field.startsWith(UNIVERSE)) refs.valueOf(it) else it }
            assertEquals(wanted.toSet(), held.toSet(), field)
        }

    /** The work's document of the list, written anew of what changed: its universes. */
    private fun indexed(source: String, id: Long): List<String> {
        val type = stores.typeOf(source).id
        inBackground { indexing.writeWaiting(type) }
        val item = ItemKey(source, id)
        return ListFacetValues.of(indexes.of(type), listOf(item))[item]?.get(UniverseFacet.KEY).orEmpty()
    }

    /** Kept for the filters in the index of the list, filled after the models. */
    private fun modelValues(source: String, id: Long): List<String> {
        val kept = indexes.of(stores.typeOf(source).id).written { ListModelValues.of(it, source, listOf(id)) }[id]
        return kept?.get(UniverseFacets.CHARACTERS).orEmpty()
    }

    /** Its card and its filters in the list, whatever the model gave it before. */
    private fun withModel(source: String, id: Long, given: String): List<String> {
        val model = mapOf(id to mapOf(UniverseFacets.UNIVERSE to given.split(", ").map(refs::valueOf)))
        return ListRows.facetsOf(stores.source(source)!!, listOf(id), model)[UniverseFacet.KEY]?.get(id).orEmpty()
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
        const val UNIVERSE = "universe"
        val GIVING = Regex("universe, the model giving \"(.+)\"")

        /** The values of a filter listed at once. */
        const val FILTERED = 50
    }
}
