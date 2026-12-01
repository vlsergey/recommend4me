package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.SiteFacetValues
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.SourceStore

/**
 * EVERYTHING A SITE SAYS OF ITS ITEM BY ITS FACETS, as the site gives it (owner, 2026-12-01: "this page must show every
 * data of the site"): of the item's values [had] — facet to keys, as the source keeps them — every facet of the
 * plugin's own the item has values of, in the plugin's order, each value by the name the site gives it. A part of a
 * facet ([io.github.vlsergey.recommend4me.source.FacetDef.partOf]) apart from the facet, which shows its own values
 * alone: ficbook's co-authors apart from its authors. The series is the site's series' own; the facets of the
 * application's layer — the universe, the characters, the work's tags — are no site's word.
 */
internal fun siteFacets(s: SourceStore, had: Map<String, List<String>>): List<SiteFacetValues> =
    s.source.schema.facets
        .filter { it.role != FacetRole.SERIES }
        .mapNotNull { def ->
            val parts = s.facetParts.filterValues { it == def.key }.keys.flatMap { had[it].orEmpty() }.toSet()
            val keys = had[def.key].orEmpty().filterNot { it in parts }
            if (keys.isEmpty()) null
            else {
                val names = s.names(def.key, keys)
                SiteFacetValues(
                    key = def.key,
                    labelKey = I18nKeys.facetLabel(s.id, def),
                    names = keys.map { names[it] ?: it },
                )
            }
        }
