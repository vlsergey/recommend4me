package io.github.vlsergey.recommend4me.series

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.TypeStore

/**
 * THE WORKS OF A SERIES OF A SITE, AND THOSE OF THAT SITE ALONE (owner, 2026-12-03: "how many unique - not linked to
 * others - works there are on this site, of how many"): [works], the normalized works its items are of; [alone], those
 * of them no other site has an item of. A site whose series has a work alone is where a work of the series waits to be
 * found on the other sites, or is of that site only.
 */
data class SiteSeriesWorks(val works: Int, val alone: Int) {
    companion object {
        /** The works of the series of the sites [refs], read by their keys: the items naming each, their works. */
        fun of(type: TypeStore, refs: Collection<SiteSeriesRef>): Map<SiteSeriesRef, SiteSeriesWorks> {
            val items = HashMap<SiteSeriesRef, List<ItemKey>>()
            refs
                .groupBy { it.source }
                .forEach { (source, of) ->
                    val s = type.source(source) ?: return@forEach
                    val facet = seriesFacetOf(s) ?: return@forEach
                    s.items.itemsWith(facet, of.map { it.key }).forEach { (key, ids) ->
                        items[SiteSeriesRef(source, key)] = ids.map { ItemKey(source, it) }
                    }
                }
            return ofItems(type, refs.associateWith { items[it].orEmpty() })
        }

        /** The works of the series of the sites whose [items] are known: each ref to its works and those alone. */
        fun ofItems(type: TypeStore, items: Map<SiteSeriesRef, List<ItemKey>>): Map<SiteSeriesRef, SiteSeriesWorks> {
            val workOf = type.works.worksOf(items.values.flatten().distinct())
            val sourcesOf =
                type.works.itemsOf(workOf.values.distinct()).mapValues { (_, keys) ->
                    keys.mapTo(HashSet()) { it.source }
                }
            return items.mapValues { (ref, keys) ->
                val works = keys.mapNotNull(workOf::get).distinct()
                SiteSeriesWorks(works.size, works.count { w -> sourcesOf[w].orEmpty().all { it == ref.source } })
            }
        }

        /** Of the series of the sites [works] of one normalized series, how many sites have a work alone. */
        fun aloneSites(works: Map<SiteSeriesRef, SiteSeriesWorks>): Int =
            works.filterValues { it.alone > 0 }.keys.map { it.source }.distinct().size
    }
}
