package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/**
 * A work keeps every value's key and its name as the site's page wrote it (user, 2026-11-18: "ideally a work keeps both
 * — the tags and the names"): a name written anew replaces it, a value given with no name keeps the one it had. Read as
 * the source's file keeps them.
 */
class FacetNameSteps(private val stores: Stores, private val queries: DatabaseQueries) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The site's page gives the work its tags [tags]: "<key>=<name>", or "<key>" of a page naming none. */
    @When("the site's page of the work {string} of {string} gives its tags {string}")
    fun tags(work: String, source: String, tags: String) {
        val values =
            tags.split(", ").map { FacetValue(it.substringBefore('='), it.substringAfter('=', "").ifEmpty { null }) }
        stores.source(source)!!.items.setFacet(idOf(source, work), Books.TAG.key, values)
    }

    /** The work's tags as its site's file keeps them, in their order: "<key>=<name>". */
    @Then("the work {string} of {string} keeps its tags {string}")
    fun kept(work: String, source: String, tags: String) {
        val sql =
            "SELECT value_key, name FROM item_facet WHERE item_id = '${idOf(source, work)}' AND facet = " +
                "'${Books.TAG.key}' ORDER BY position"
        val rows = queries.queryDatabase(DatabaseQuery("$source/source", sql)).body!!.rows
        assertEquals(tags.split(", "), rows.map { "${it[0]}=${it[1]}" })
    }
}
