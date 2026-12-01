package io.github.vlsergey.recommend4me.source

/**
 * THE PLUGIN'S FACETS THAT ARE PARTS OF ANOTHER ([FacetDef.partOf]), JOINED TO IT AS EITHER IS WRITTEN (owner,
 * 2026-12-01: "a field of the co-authors of its own for the plugin, the author and the co-authors one array for the
 * core"): ficbook's co-authors, which a list's card does not show and a work's page does. A part is kept as the plugin
 * writes it; the facet it is a part of — the one the application reads — holds its own values and the parts' after
 * them, so a write of either keeps the other's.
 */
internal class FacetParts(private val store: SourceStore) {

    /**
     * Of a write of the [values] of a [facet] of the item: the facet the application reads and the values to write it
     * with. Of a part, the part itself written here, and the facet it is a part of with its own values — what it had
     * but the part's, as the part was — and the part's after them; of any other facet, the values given and its parts'
     * after them.
     */
    fun joined(itemId: Long, facet: String, values: List<FacetValue>): Pair<String, List<FacetValue>> {
        val whole = store.facetParts[facet]
        val parts = store.facetParts.filterValues { it == facet }.keys
        return when {
            whole != null -> {
                val had = store.items.facets(itemId)
                val own = had[whole].orEmpty() - had[facet].orEmpty().toSet()
                store.items.setFacet(itemId, facet, values)
                whole to own.map { FacetValue(it) } + values
            }
            parts.isEmpty() -> facet to values
            else -> {
                val had = store.items.facets(itemId)
                facet to values + parts.flatMap { had[it].orEmpty() }.map { FacetValue(it) }
            }
        }
    }
}
