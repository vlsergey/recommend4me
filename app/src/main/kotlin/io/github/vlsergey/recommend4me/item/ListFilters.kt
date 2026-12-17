package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.FacetFilter
import io.github.vlsergey.recommend4me.api.model.FilterValue
import io.github.vlsergey.recommend4me.api.model.FilterValues
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.contenttype.StandardFacet
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.worklist.ListCounts
import io.github.vlsergey.recommend4me.worklist.ListIndex
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListSelection
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

/** THE FILTERS OF THE LIST of a content type: its filter facets, the values of each, the steps of a scale. */
@Component
class ListFilters(private val stores: Stores, private val indexes: ListIndexes) {

    /**
     * The filter facets of a content type, without their values: no work read, no model run — shown at once. The values
     * of each are read apart, when it is opened or chosen by ([filterValues]).
     */
    fun facets(typeId: String): List<FacetFilter> {
        val type = stores.type(typeId) ?: return emptyList()
        val filters = LinkedHashMap<String, FacetFilter>()
        type.sources.forEach { s ->
            s.schema.facets
                .filter { it.filter }
                .forEach { def ->
                    filters.getOrPut(filterId(s, def)) {
                        FacetFilter(
                            id = filterId(s, def),
                            labelKey = I18nKeys.facetLabel(s.id, def),
                            noneLabelKey = if (def.none) I18nKeys.facetNoneLabel(s.id, def) else null,
                            ordered = (def.standard?.ordered == true).takeIf { it },
                        )
                    }
                }
        }
        return filters.values.toList()
    }

    /**
     * A PAGE OF THE VALUES OF ONE FILTER FACET with how many works have each — every source of the type that has it —
     * and how many have none: counted exactly of the index of the list ([ListCounts]), of the site's values, the
     * model's kept and the user's answers on top; no work read of the databases, no model run (user, 2026-11-17: of the
     * chain over every work at every opening, of the model's shares counted otherwise). Of the values named holding
     * [query] alone when one is ([ValueSearch]); the most works first, a page of [limit] from the [offset] chosen in
     * the database, the total counted by the same filter; of a scale every value in its order, one no work has with
     * nought. The values [keys] — those a choice names — told besides, wherever they stand. Null of no such type or
     * filter.
     */
    fun filterValues(
        typeId: String,
        facetId: String,
        query: String?,
        offset: Int,
        limit: Int,
        keys: Collection<String>,
    ): FilterValues? {
        val type = stores.type(typeId)
        val having =
            type?.sources.orEmpty().mapNotNull { s ->
                s.schema.facets.firstOrNull { it.filter && filterId(s, it) == facetId }?.let { s to it }
            }
        if (type == null || having.isEmpty()) return null
        val index = indexes.of(typeId)
        val scale = having.firstNotNullOfOrNull { (_, def) -> def.standard?.takeIf { it.ordered } }
        val among = query?.trim()?.takeIf { it.isNotEmpty() && scale == null }?.let { amongNamed(type, having, it) }
        val page =
            scale?.let { stepsOf(index, facetId, it) }
                ?: ListCounts.page(index, facetId, among, offset.coerceAtLeast(0), limit.coerceIn(1, MOST_VALUES))
        // A value chosen that no work has now is told all the same, of nought, named
        val asked =
            keys
                .filter { k -> page.none { it.first == k } }
                .distinct()
                .let { off ->
                    val counted = ListCounts.of(index, facetId, off)
                    off.associateWith { counted[it] ?: 0 }
                }
        val told = Told(ValueNames.of(having, (page.map { it.first } + asked.keys).toSet()), scale)
        return FilterValues(
            propertyValues = page.map(told::value),
            total = if (scale != null) page.size else ListCounts.total(index, facetId, among),
            itemsWithout = ListCounts.without(index, facetId, having.map { it.first.id }),
            asked = (page.filter { it.first in keys } + asked.toList()).map(told::value),
        )
    }

    /** A value as the filter tells it: by its names ([named]), of a [scale] by the interface's words of its step. */
    private class Told(private val named: ValueNames, private val scale: StandardFacet?) {
        fun value(counted: Pair<String, Int>): FilterValue {
            val (key, items) = counted
            return FilterValue(
                key = key,
                name = named.names[key] ?: key,
                nameKey = named.nameKeys[key] ?: scale?.let { I18nKeys.standardValueOf(it, key) },
                items = items,
            )
        }
    }

    /**
     * Every step of the [scale] of the filter facet in its order, with how many items have it: one no item has, nought.
     */
    private fun stepsOf(index: ListIndex, facetId: String, scale: StandardFacet): List<Pair<String, Int>> {
        val steps = scale.values.orEmpty().map { it.key }
        val counts = ListCounts.of(index, facetId, steps)
        return steps.map { it to (counts[it] ?: 0) }
    }

    /**
     * The values of the filter facet of the sources [having] it named holding [query] ([ValueSearch]): of a pairing,
     * those of its characters, found among the values of the index of the list.
     */
    private fun amongNamed(type: TypeStore, having: List<Pair<SourceStore, FacetDef>>, query: String): Set<String> {
        val index = indexes.of(type.id)
        val universes = type.takeIf { it.type.universes }?.universes
        return having.flatMapTo(HashSet()) { (s, def) ->
            ValueSearch.keysOf(s, universes, def.key, query) { pieces ->
                ListCounts.keysHolding(index, filterId(s, def), pieces)
            }
        }
    }

    /** The names of values of a filter facet: of the sites' words ([names]), of the interface's ([nameKeys]). */
    private class ValueNames(val names: Map<String, String>, val nameKeys: Map<String, String>) {
        companion object {
            /**
             * The names of the [keys] of the facet as the sources [having] it name them, a made-up value the user's.
             */
            fun of(having: List<Pair<SourceStore, FacetDef>>, keys: Set<String>): ValueNames {
                val names = HashMap<String, String>()
                val nameKeys = HashMap<String, String>()
                having.forEach { (s, def) ->
                    names += s.names(def.key, keys)
                    keys.forEach { key ->
                        val nameKey = s.kinds.read(def.key, key)?.let { s.nameKey(def.key, it) }
                        nameKey?.let { nameKeys.putIfAbsent(key, it) }
                    }
                }
                having.forEach { (s, def) ->
                    val unnamed = keys.filter { it !in names }
                    if (unnamed.isNotEmpty())
                        s.corrections.onValues
                            .facetsWith(def.key, s.kinds.of(def.key).readAll(unnamed), named = true)
                            .forEach { names.putIfAbsent(it.key.text, it.name!!) }
                }
                return ValueNames(names, nameKeys)
            }
        }
    }

    /** Both the page and its count apply the same defaults, validation and scale ranges. */
    fun selection(type: String, q: ItemQuery): ListSelection {
        val ranges =
            q.ranges.orEmpty().map {
                NumberRange.parse(it)
                    ?: throw Refusal.BAD_RANGE.refuse(
                        HttpStatus.BAD_REQUEST,
                        "The range '$it' is not 'number=from..to'",
                        "range" to it,
                    )
            }
        val facets =
            q.facets.orEmpty().map { c ->
                // Of a scale, the values from one to the other alone
                val range = if (c.from == null && c.to == null) null else rangeOf(type, c.facet, c.from, c.to)
                FacetChoice(c.facet, c.hidden.orEmpty().toSet(), c.shown?.toSet(), c.withoutHidden == true, range)
            }
        return ListSelection(
            ItemView.valueOf((q.view ?: ItemQuery().view!!).name),
            facets,
            q.sources?.toSet()?.takeIf { it.isNotEmpty() },
            ranges,
        )
    }

    /**
     * The values of the scale from [from] to [to] of the filter facet [facet] of the type; null of a facet that is no
     * scale.
     */
    private fun rangeOf(typeId: String, facet: String, from: String?, to: String?): Set<String>? =
        stores
            .type(typeId)
            ?.sources
            ?.firstNotNullOfOrNull { s ->
                s.schema.facets.firstOrNull { it.filter && filterId(s, it) == facet }?.standard?.takeIf { it.ordered }
            }
            ?.between(from, to)
            ?.toSet()
}

/** The most values of a filter asked for at once. */
private const val MOST_VALUES = 500
