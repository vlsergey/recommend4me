package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.source.SourceSchema

/**
 * THE VALUES OF AN ITEM THE SITE DOES NOT KEEP, READ OF WHAT IT KEEPS (owner, 2026-12-06: "the values are kept in the
 * database in the form closest to the site"): a facet told of the site's own value by its plugin
 * ([io.github.vlsergey.recommend4me.source.FacetDef.told] — the age ratings author.today's "18+" lets, every game of
 * F95zone's), and one the site gives when its original lets one alone
 * ([io.github.vlsergey.recommend4me.source.FacetDef.givenByOriginal] — the age rating of a site stating one). Read with
 * the item's own values, of the facets of the [schema] — the source's and its layer's —, never written.
 */
internal class ToldFacets(schema: SourceSchema) {
    private val told = schema.facets.mapNotNull { f -> f.told?.let { f.key to it } }.toMap()
    private val given =
        schema.facets.filter { it.givenByOriginal }.mapNotNull { f -> f.originalFacet?.let { f.key to it } }

    /** Whether the facet's values are read so: none of it is written. */
    fun has(facet: String): Boolean = facet in told || given.any { it.first == facet }

    /** The facets the values of the facet are read of: none of one every work has alike. */
    fun from(facet: String): List<String> =
        told[facet]?.let { listOfNotNull(it.by) } ?: given.filter { it.first == facet }.map { it.second }

    /** The values of an item whose own are [own]: its own, and those read of them. */
    fun with(own: Map<String, List<String>>): Map<String, List<String>> {
        if (told.isEmpty() && given.isEmpty()) return own
        val out = HashMap(own)
        told.forEach { (facet, t) -> t.of(own).takeIf { it.isNotEmpty() }?.let { out[facet] = it } }
        given.forEach { (facet, original) -> out[original]?.singleOrNull()?.let { out[facet] = listOf(it) } }
        return out
    }
}
