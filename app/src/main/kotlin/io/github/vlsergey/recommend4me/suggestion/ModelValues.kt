package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * The values of an item's facets as the application reads them before the user's corrections: the site's — never any
 * taken away — and, of a facet the application works out
 * ([FacetDef.infer][io.github.vlsergey.recommend4me.source.FacetDef.infer]), every value the model says the item more
 * likely has than not.
 */
object ModelValues {

    /** More likely than not: the boundary a chance of a facet not calibrated is read by ([Chance.likely]). */
    const val LIKELY = 0.5

    /**
     * How many values of a facet of the layer a work is offered at least that the user has not answered on and the site
     * does not give: besides every value more likely than not, the likeliest others up to this many, likely or not —
     * the user's choice. Of a facet of tags, so many of each group of them (owner, 2026-12-12: the rules of the
     * candidates are of the groups, not of all the tags at once).
     */
    const val OFFERED = 3

    /**
     * The values to offer beside those a work is shown with: of [chances] (value to chance), the likeliest the work is
     * not shown with, the user has not answered on and the site does not give ([fromSite]) — as many as lack to make
     * [OFFERED] with the [shown] values of that kind, of each group of them ([groupOf]: the group of a value, one for
     * every value of a facet that has none), the likeliest first.
     */
    fun offered(
        chances: Map<ValueKey, Double>,
        shown: Set<ValueKey>,
        answered: Set<ValueKey>,
        fromSite: Set<ValueKey>,
        groupOf: (ValueKey) -> String?,
    ): List<ValueKey> {
        val open = shown.filter { it !in answered && it !in fromSite }.groupingBy(groupOf).eachCount()
        return chances.entries
            .filter { (key, _) -> key !in shown && key !in answered && key !in fromSite }
            .groupBy { groupOf(it.key) }
            .flatMap { (group, its) ->
                its.sortedByDescending { it.value }.take((OFFERED - (open[group] ?: 0)).coerceAtLeast(0))
            }
            .sortedByDescending { it.value }
            .map { it.key }
    }

    fun of(
        schema: SourceSchema,
        site: Map<String, List<ValueKey>>,
        chances: Map<String, Map<ValueKey, Chance>>?,
    ): Map<String, List<ValueKey>> {
        val worked =
            if (chances.isNullOrEmpty()) emptyList() else schema.facets.filter { it.infer && it.key in chances }
        return if (worked.isEmpty()) site else withGiven(site, chances.orEmpty(), worked)
    }

    /** The [site]'s values with those the model gives of every facet it works out ([worked]) of the [chances]. */
    private fun withGiven(
        site: Map<String, List<ValueKey>>,
        chances: Map<String, Map<ValueKey, Chance>>,
        worked: List<FacetDef>,
    ): Map<String, List<ValueKey>> {
        val out = LinkedHashMap(site)
        worked.forEach { def ->
            val own = site[def.key].orEmpty()
            // Of a facet of one value, the likeliest alone — and none beside the site's own; of one every
            // work has ([FacetDef.required]), the likeliest however likely
            val given =
                given(chances[def.key].orEmpty())
                    .filter { it !in own }
                    .let {
                        if (!def.single) it
                        else if (own.isNotEmpty()) emptyList()
                        else
                            it.take(1).ifEmpty {
                                if (def.required) listOfNotNull(likeliest(chances[def.key].orEmpty())) else emptyList()
                            }
                    }
            if (given.isNotEmpty()) out[def.key] = own + given
        }
        return out
    }

    /** The likeliest value the item has not already of the [chances]; none of none. */
    fun likeliest(chances: Map<ValueKey, Chance>): ValueKey? =
        chances.values.filter { !it.had }.maxByOrNull { it.chance }?.key

    /**
     * The values the model gives an item of a facet it works out — and every draft of the layer ([Chance.drafted]) —
     * the likeliest first.
     */
    fun given(chances: Map<ValueKey, Chance>): List<ValueKey> =
        chances.values.filter(::isGiven).sortedByDescending { it.chance }.map { it.key }

    /** Whether the model gives the value of a [chance] — or it is a draft of the layer —, the work not having it. */
    fun isGiven(chance: Chance): Boolean = !chance.had && (chance.drafted || chance.likely)

    /**
     * The values of an item's [chances] a card or a work's facets may show with their names: those it has and those
     * given. Not every value kept — thousands of a universe's characters are, of a work of it — the few offered beside
     * them named apart, when shown.
     */
    fun named(chances: Map<ValueKey, Chance>?): List<ValueKey> =
        chances.orEmpty().values.filter { it.had || it.drafted || it.likely }.map { it.key }
}
