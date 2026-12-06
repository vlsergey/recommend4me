package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The list of a site's works as the library shows it: its views by the grades, sorted — by the date updated on the
 * site, added to the application, a number of the site's —, filtered by the values of a field hidden or shown alone,
 * limited to a range of a number, both ends included, an end left out open; a range not understood refused. Of the
 * site's works alone: the one application of the tests holds the other scenarios' works too.
 */
class LibrarySteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val indexing: ListIndexing,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The list of the site's works, its index written of what changed, as the background does a second after. */
    private fun list(source: String, query: ItemQuery): ItemPage {
        val type = stores.typeOf(source).id
        inBackground { indexing.writeWaiting(type) }
        return items.page(type, query.copy(sources = listOf(source)))
    }

    /**
     * The list of the site's works as the user sets it, a row a setting of it and what it shows: "all", "graded", "not
     * graded"; sorted "updated last first", "added last first", "by <number>"; filtered "hiding <filter> <values>",
     * "showing <filter> <value> alone" (every other hidden), "showing no <filter>"; limited "of <number>=<from>..<to>".
     * What it shows: the number of its works, its works (in any order), its works "<first>, …" it begins with, or
     * "refused".
     */
    @Then("the list of the works of {string} shows:")
    fun shows(source: String, rows: DataTable) =
        rows.asLists().forEach { (how, shown) -> check(source, how.orEmpty(), shown.orEmpty()) }

    private fun check(source: String, how: String, shown: String) {
        val query = queryOf(how)
        if (shown == "refused") {
            val refused = assertFailsWith<Refused>(how) { list(source, query) }
            assertEquals(mapOf("range" to query.ranges!!.single()), refused.params, how)
            return
        }
        val page = list(source, query)
        val listed = page.items.map { it.item }
        when {
            shown.toIntOrNull() != null -> assertEquals(shown.toInt(), page.total, how)
            shown.endsWith(", …") -> {
                val first = shown.removeSuffix(", …").split(", ").map { idOf(source, it) }
                assertEquals(first, listed.take(first.size), how)
            }
            else -> assertEquals(shown.split(", ").map { idOf(source, it) }.toSet(), listed.toSet(), how)
        }
    }

    private fun queryOf(how: String): ItemQuery {
        val words = how.split(' ')
        val all = ItemQuery(view = ItemView.ALL, sort = ItemSort.SCORE)
        return when {
            how == "all" -> all
            how == "graded" -> all.copy(view = ItemView.RATED)
            how == "not graded" -> all.copy(view = ItemView.UNRATED)
            how == "updated last first" -> all.copy(sort = ItemSort.UPDATED)
            how == "added last first" -> all.copy(sort = ItemSort.ADDED)
            how.startsWith("by ") -> all.copy(sort = ItemSort.NUMBER, sortNumber = words[1])
            how.startsWith("of ") -> all.copy(ranges = listOf(words[1]))
            how.startsWith("hiding ") ->
                all.copy(
                    facets = listOf(FacetChoice(words[1], hidden = how.substringAfter("${words[1]} ").split(", ")))
                )
            how.startsWith("showing no ") -> all.copy(facets = listOf(FacetChoice(words[2], shown = emptyList())))
            how.startsWith("showing ") && how.endsWith(" alone") ->
                all.copy(facets = listOf(FacetChoice(words[1], hidden = listOf(words[2]), shown = listOf(words[2]))))
            else -> error("no way \"$how\" of the list")
        }
    }
}
