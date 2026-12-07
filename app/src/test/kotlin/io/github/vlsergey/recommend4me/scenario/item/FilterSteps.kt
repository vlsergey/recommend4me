package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.contenttype.TypesController
import io.github.vlsergey.recommend4me.i18n.TranslationsController
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.SearchController
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.json.JsonMapper

/**
 * The filters of the list of a content type as the user reads them — their names, the name of the works of none, a
 * scale's steps — and the values they offer: a page at a time, the most works first, then by the key; of a name holding
 * a line, any case; the values a choice names told besides wherever they stand. And the values of a site's field the
 * user may add to a work: the most used first, of a piece typed of a name or a key holding it.
 */
class FilterSteps(
    private val filters: FiltersController,
    private val types: TypesController,
    private val search: SearchController,
    private val translations: TranslationsController,
) {
    /** The word of the qualified key [key] ("<namespace>:<key>") in [language], as the interface reads it. */
    private fun word(key: String, language: String): String? {
        val words = translations.translations(key.substringBefore(':'), language).body ?: return null
        return JSON.readTree(words).get(key.substringAfter(':'))?.asString()
    }

    /**
     * The filters of the list among those it has, a row a filter: its id ("filter"), and as the row says: "kind" —
     * "number" (a number limited to a range), "scale" (its "values" every step in order), "values" —; the key it is
     * told by ("told by"), its name ("named") and the name of the works of none ("none named") in the "language".
     */
    @Then("the list of {string} filters, among others, by:")
    fun filtersBy(type: String, rows: DataTable) {
        val listed = filters.listFacets(type).body!!
        val numbers = types.listTypes().body!!.single { it.id == type }.filterNumbers.map { it.id }
        rows.asMaps().forEach { row ->
            val id = row.getValue("filter")!!
            if (row["kind"] == "number") {
                assertTrue(id in numbers, "$id among the numbers $numbers")
                return@forEach
            }
            val filter = listed.singleOrNull { it.id == id } ?: error("no filter $id among ${listed.map { it.id }}")
            row["told by"]?.let { assertEquals(it, filter.labelKey, id) }
            val language = row["language"] ?: "en"
            row["named"]?.let { assertEquals(it, word(filter.labelKey, language), id) }
            row["none named"]?.let { assertEquals(it, filter.noneLabelKey?.let { k -> word(k, language) }, id) }
            if (row["kind"] == "scale") {
                assertEquals(true, filter.ordered, id)
                val steps = filters.listFilterValues(type, id, null, 0, LIMIT, null).body!!.propertyValues
                assertEquals(row["values"]!!.split(", "), steps.map { it.key }, id)
            }
        }
    }

    /**
     * The values a filter offers, a row a page of them: "from" and "count" of the page (all from the first of none),
     * "typed" a piece of their names, "also asked" a value a choice names; the "values" shown, each "<key>" or "<key>
     * (<works>)", "of" their total, "asked told" the values asked told besides.
     */
    @Then("the filter {string} of the list of {string} offers:")
    fun offers(filter: String, type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val from = row["from"]?.toInt() ?: 0
            val asked = row["also asked"]?.split(", ")
            val page =
                filters.listFilterValues(type, filter, row["typed"], from, row["count"]?.toInt() ?: LIMIT, asked).body!!
            val values = expected(row.getValue("values")!!)
            assertEquals(values.map { it.first }, page.propertyValues.map { it.key }, "$row")
            values.forEach { (key, works) ->
                works?.let { assertEquals(it, page.propertyValues.single { v -> v.key == key }.items, key) }
            }
            row["of"]?.let { assertEquals(it.toInt(), page.total, "$row") }
            row["asked told"]?.let { assertEquals(it.split(", "), page.asked!!.map { v -> v.key }, "$row") }
        }

    /**
     * The values of the site's field offered to add to a work, a row a piece "typed" (none of a blank one), and of what
     * is offered: the values it "begins with", "includes", or "is" — each "<key>" or "<key> (<works>)".
     */
    @Then("the field {string} of the works of {string} offers to add:")
    fun offersToAdd(facet: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val typed = row["typed"]?.ifBlank { null }
            row["begins with"]?.let { first ->
                val offered = search.listFacetValues(source, facet, typed, FIRST).body!!.map { it.key }
                assertEquals(expected(first).map { it.first }, offered.take(expected(first).size), "$row")
            }
            val offered = search.listFacetValues(source, facet, typed, LIMIT).body!!
            row["includes"]?.let { among ->
                val keys = offered.map { it.key }
                assertTrue(expected(among).all { it.first in keys }, "$among among $keys")
            }
            row["is"]?.let { all ->
                val values = expected(all)
                assertEquals(values.map { it.first }, offered.map { it.key }, "$row")
                values.forEach { (key, works) ->
                    works?.let { assertEquals(it, offered.single { v -> v.key == key }.items, key) }
                }
            }
        }

    /** The values "<key>" or "<key> (<works>)" by commas: each its key and the number of its works, if told. */
    private fun expected(values: String): List<Pair<String, Int?>> =
        values.split(", ").map { v ->
            v.substringBefore(" (") to v.substringAfter(" (", "").removeSuffix(")").toIntOrNull()
        }

    private companion object {
        val JSON: JsonMapper = JsonMapper.builder().build()

        /** A page holding every value of a filter or a field of the scenario. */
        const val LIMIT = 50

        /** The values the field of a value to add offers first. */
        const val FIRST = 2
    }
}
