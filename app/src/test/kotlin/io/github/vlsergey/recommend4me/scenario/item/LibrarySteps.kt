package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * The list of a site's works as the library shows it: its views by the grades, sorted — by the date updated on the
 * site, added to the application, a number of the site's —, filtered by the values of a field hidden or shown alone,
 * limited to a range of a number, both ends included, an end left out open; a range not understood refused. Of the
 * site's works alone: the one application of the tests holds the other scenarios' works too.
 */
class LibrarySteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The list of the site's works, once the background has done what it does a second after a change. */
    private fun list(source: String, query: ItemQuery): ItemPage {
        background.run()
        return items.page(stores.typeOf(source).id, query)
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
        val query = queryOf(how).copy(sources = listOf(source))
        if (shown == "refused") {
            val refused = assertFailsWith<Refused>(how) { list(source, query) }
            assertEquals(mapOf("range" to query.ranges!!.single()), refused.params, how)
            val count = assertFailsWith<Refused>(how) { items.countItems(stores.typeOf(source).id, query) }
            assertEquals(refused.params, count.params)
            return
        }
        if (shown.toIntOrNull() != null) {
            background.run()
            assertEquals(shown.toInt(), items.countItems(stores.typeOf(source).id, query).body, how)
            return
        }
        val listed = list(source, query).items.map { it.item }
        when {
            shown.endsWith(", …") -> {
                val first = shown.removeSuffix(", …").split(", ").map { idOf(source, it) }
                assertEquals(first, listed.take(first.size), how)
            }
            else -> assertEquals(shown.split(", ").map { idOf(source, it) }.toSet(), listed.toSet(), how)
        }
    }

    /** Follow the offset the list returns even when the next page repeats an earlier work. */
    @Then("the list of {string} by last update, limit {int}, gives these pages:")
    fun pages(source: String, limit: Int, rows: DataTable) {
        val query = ItemQuery(view = ItemView.ALL, sources = listOf(source), sort = ItemSort.UPDATED, limit = limit)
        var offset: Int? = 0
        for (row in rows.asMaps()) {
            val page = list(source, query.copy(offset = checkNotNull(offset)))
            assertNull(page.total)
            assertEquals(row.getValue("cards")!!.split(", ").map { idOf(source, it) }, page.items.map { it.item })
            assertEquals(row["next"]?.toInt(), page.nextOffset)
            offset = page.nextOffset
        }
    }

    private fun queryOf(how: String): ItemQuery {
        val words = how.split(' ')
        val all = ItemQuery(view = ItemView.ALL, sort = ItemSort.SCORE)
        return when {
            how == "all" -> all
            how == "graded" -> all.copy(view = ItemView.RATED)
            how == "not graded" -> all.copy(view = ItemView.UNRATED)
            how == "by interest" -> all.copy(sort = ItemSort.INTEREST)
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
