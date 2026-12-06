package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.contenttype.TypesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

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
    private val types: TypesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun idsOf(source: String, works: String) = works.split(", ").map { idOf(source, it) }

    /** The list of the site's works, its index written of what changed, as the background does a second after. */
    private fun list(
        source: String,
        view: ItemView = ItemView.ALL,
        sort: ItemSort = ItemSort.SCORE,
        sortNumber: String? = null,
        facets: List<FacetChoice>? = null,
        ranges: List<String>? = null,
    ): ItemPage {
        val type = stores.typeOf(source).id
        inBackground { indexing.writeWaiting(type) }
        val query =
            ItemQuery(
                view = view,
                sort = sort,
                sortNumber = sortNumber,
                facets = facets,
                sources = listOf(source),
                ranges = ranges,
            )
        return items.page(type, query)
    }

    private fun listed(page: ItemPage) = page.items.map { it.item }

    @Then("the works of {string} are {int}")
    fun count(source: String, works: Int) = assertEquals(works, list(source).total)

    @Then("the works of {string} are {string}")
    fun works(source: String, works: String) = assertEquals(idsOf(source, works).toSet(), listed(list(source)).toSet())

    @Then("the works of {string} updated last first begin with {string}")
    fun updatedFirst(source: String, work: String) =
        assertEquals(idOf(source, work), listed(list(source, sort = ItemSort.UPDATED)).first())

    @Then("the works of {string} added last first begin with {string}")
    fun addedFirst(source: String, work: String) =
        assertEquals(idOf(source, work), listed(list(source, sort = ItemSort.ADDED)).first())

    @Then("the works of {string} by the number {string} begin with {string}")
    fun byNumber(source: String, number: String, work: String) =
        assertEquals(idOf(source, work), listed(list(source, sort = ItemSort.NUMBER, sortNumber = number)).first())

    @Then("of the works of {string} {int} graded and {int} not")
    fun graded(source: String, graded: Int, not: Int) =
        assertEquals(
            graded to not,
            list(source, view = ItemView.RATED).total to list(source, view = ItemView.UNRATED).total,
        )

    /** The graded works listed, a work of several items one row. */
    @Then("the graded works of {string} are {int}")
    fun gradedRows(source: String, rows: Int) = assertEquals(rows, list(source, view = ItemView.RATED).total)

    @Then("the works of {string} hiding the {string} {string} are {int}")
    fun hidingCount(source: String, filter: String, values: String, works: Int) =
        assertEquals(works, list(source, facets = listOf(FacetChoice(filter, hidden = values.split(", ")))).total)

    @Then("the works of {string} hiding the {string} {string} are {string}")
    fun hiding(source: String, filter: String, values: String, works: String) =
        assertEquals(
            idsOf(source, works),
            listed(list(source, facets = listOf(FacetChoice(filter, hidden = values.split(", "))))),
        )

    /** The values shown alone: every other hidden, the hidden list not read. */
    @Then("the works of {string} showing the {string} {string} alone, though hidden, are {string}")
    fun showing(source: String, filter: String, value: String, works: String) =
        assertEquals(
            idsOf(source, works),
            listed(list(source, facets = listOf(FacetChoice(filter, hidden = listOf(value), shown = listOf(value))))),
        )

    @Then("no work of {string} is shown of no {string} shown")
    fun noneShown(source: String, filter: String) =
        assertEquals(0, list(source, facets = listOf(FacetChoice(filter, shown = emptyList()))).total)

    @Then("the numbers {string} is filtered by include {string}")
    fun filteredBy(type: String, number: String) =
        assertTrue(number in types.listTypes().body!!.single { it.id == type }.filterNumbers.map { it.id })

    @Then("the works of {string} of the range {string} are {string}")
    fun ranged(source: String, range: String, works: String) =
        assertEquals(idsOf(source, works).toSet(), listed(list(source, ranges = listOf(range))).toSet())

    @Then("the works of {string} of the range {string} are {int}")
    fun rangedCount(source: String, range: String, works: Int) =
        assertEquals(works, list(source, ranges = listOf(range)).total)

    @Then("the range {string} of the works of {string} is refused")
    fun rangeRefused(range: String, source: String) =
        assertEquals(
            mapOf("range" to range),
            assertFailsWith<Refused> { list(source, ranges = listOf(range)) }.params,
        )

    @Then("the text of the work {string} of {string} is {string}")
    fun text(work: String, source: String, text: String) =
        assertEquals(text, items.getItem(source, idOf(source, work)).body!!.texts.single().content)
}
