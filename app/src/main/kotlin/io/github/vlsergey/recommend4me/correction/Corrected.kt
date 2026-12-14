package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * A source's values with the user's answers on them: what the interface shows, the search finds and the model learns
 * from. Its title, texts and numbers are the site's as they are.
 */
object Corrected {

    /**
     * The facets of an item ([site], facet to keys) with the values the user added and without those taken away; of a
     * facet of one value ([single]), a value the user added takes the place of every other.
     */
    fun facets(
        site: Map<String, List<ValueKey>>,
        corrections: List<FacetCorrection>,
        single: Set<String> = emptySet(),
    ): Map<String, List<ValueKey>> {
        if (corrections.isEmpty()) return site
        val out = LinkedHashMap<String, MutableList<ValueKey>>()
        site.forEach { (facet, keys) -> out[facet] = keys.toMutableList() }
        corrections.filter { it.added && it.facet in single }.map { it.facet }.toSet().forEach { out.remove(it) }
        corrections.forEach { c ->
            val list = out.getOrPut(c.facet) { ArrayList() }
            if (c.added) {
                if (c.key !in list) list += c.key
            } else list.remove(c.key)
        }
        return out.filterValues { it.isNotEmpty() }
    }
}
