package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.Stores

/**
 * A site's page naming a work's tags as it likes (user, 2026-11-18: "ideally a work keeps both — the tags and the
 * names"): a name written anew replaces the one kept, a value given with no name keeps the one it had.
 */
class FacetNameSteps(private val stores: Stores) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The site's page gives the work its tags [tags]: "<key>=<name>", or "<key>" of a page naming none. */
    @When("the site's page of the work {string} of {string} gives its tags {string}")
    fun tags(work: String, source: String, tags: String) {
        val values =
            tags.split(", ").map { FacetValue(it.substringBefore('='), it.substringAfter('=', "").ifEmpty { null }) }
        stores.source(source)!!.items.setFacet(idOf(source, work), Books.TAG.key, values)
    }
}
