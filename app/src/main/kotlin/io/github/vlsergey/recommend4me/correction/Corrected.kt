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
    ): Map<String, List<ValueKey>> = if (corrections.isEmpty()) site else applied(site, corrections, single)

    /** Own the result map so that tag closure can update it too. Lists untouched by answers stay shared. */
    internal fun applied(
        site: Map<String, List<ValueKey>>,
        corrections: List<FacetCorrection>,
        single: Set<String>,
    ): MutableMap<String, List<ValueKey>> {
        val out = LinkedHashMap(site)
        // Grouping preserves the first appearance of new and replaced facets and the order of their answers.
        for ((facet, answers) in corrections.groupBy { it.facet }) {
            if (facet in single && answers.any { it.added }) out.remove(facet)
            val keys = out[facet].orEmpty()
            var changed: MutableList<ValueKey>? = null
            for (answer in answers) {
                if (answer.added == (answer.key in (changed ?: keys))) continue
                val list = changed ?: keys.toMutableList().also { changed = it }
                if (answer.added) list.add(answer.key) else list.remove(answer.key)
            }
            changed?.let { out[facet] = it }
        }
        out.values.removeAll { it.isEmpty() }
        return out
    }
}
