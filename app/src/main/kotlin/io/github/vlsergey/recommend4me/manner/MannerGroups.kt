package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.author.authorFacetOf
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.WorkClusters

/** The groups of works a manner is of: a normalized author's works, a normalized series' works. */
enum class MannerGroup {
    /** Of a normalized author, by the author's id. */
    AUTHOR,

    /** Of a normalized series, by the series' number. */
    SERIES,
}

/** Sum one representative text per normalized work. Authors are shared across content types. */
internal object MannerGroups {
    /** A series has one type. An author has one stored top for all their works across all types. */
    fun refresh(types: List<TypeStore>, kind: MannerGroup, ids: List<Long>): Map<TypeStore, Set<ItemKey>> {
        if (ids.isEmpty() || types.isEmpty()) return emptyMap()
        val repository = types.first().groupTops
        val stored = repository.of(kind, ids)
        val affected = HashMap<TypeStore, MutableSet<ItemKey>>()
        ids.chunked(PORTION).forEach { portion ->
            val members =
                when (kind) {
                    MannerGroup.AUTHOR -> authorItems(types, portion)
                    MannerGroup.SERIES -> mapOf(types.single() to seriesItems(types.single(), portion))
                }
            val inputs = members.mapValues { (type, groups) -> Inputs(type, groups) }
            for (id in portion) {
                val texts = inputs.values.flatMap { it.topsOf(id) }
                val sum = sumOf(texts.sortedWith(compareBy({ it.first.source }, { it.first.id })))
                if (sum?.pack()?.contentEquals(stored[id]?.pack()) ?: (stored[id] == null)) continue
                repository.save(kind, id, sum)
                inputs.forEach { (type, input) ->
                    val items = input.itemsOf(id)
                    if (items.isNotEmpty()) affected.getOrPut(type) { HashSet() } += items
                }
            }
        }
        return affected
    }

    /** Read each work's top once per portion, including editions on other sites of the same type. */
    private class Inputs(type: TypeStore, groups: Map<Long, List<ItemKey>>) {
        private val clusters = WorkClusters.of(type.links.groupsOf(groups.values.flatten().distinct()))
        private val works = groups.mapValues { (_, items) -> items.map(clusters::representative).distinct() }
        private val tops = type.mannerTops.items.ofWorks(clusters, works.values.flatten().distinct())

        fun topsOf(id: Long) = works[id].orEmpty().mapNotNull(tops::get)

        fun itemsOf(id: Long) = works[id].orEmpty().flatMap(clusters::members)
    }

    /** The top of a group of the tops its works are read by [kept]: their sum; none of none. */
    private fun sumOf(kept: List<Pair<ItemKey, KeptTop>>): WordTop? =
        kept
            .takeIf { it.isNotEmpty() }
            ?.let { WordSums().also { sums -> kept.forEach { sums.add(it.second.top) } }.top(WordTop.WORDS) }

    /** Authors of the normalized works, including authors named by a different site of the same work. */
    fun authorsOfWorks(type: TypeStore, works: Collection<Long>): Set<Long> =
        authorsOf(type, type.works.itemsOf(works).values.flatten()).values.flatten().toSet()

    /**
     * Of the [items], the normalized authors each names, as groups: the site's values of those [read] already by source
     * not read again.
     */
    fun authorsOf(
        type: TypeStore,
        items: Collection<ItemKey>,
        read: Map<String, Map<Long, Map<String, List<String>>>> = emptyMap(),
    ): Map<ItemKey, Set<Long>> {
        val out = HashMap<ItemKey, MutableSet<Long>>()
        items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            val s = type.source(source) ?: return@forEach
            val facet = authorFacetOf(s) ?: return@forEach
            val named = (read[source] ?: s.items.facetsOf(ids)).mapValues { it.value[facet].orEmpty() }
            val bound = s.authors.bindingsOf(s.id, named.values.flatten())
            named.forEach { (id, authors) ->
                val own = authors.mapNotNull(bound::get)
                if (own.isNotEmpty()) out.getOrPut(ItemKey(source, id)) { HashSet() } += own
            }
        }
        return out
    }

    /** Resolve all site accounts together, then read the works by author key once per site. */
    private fun authorItems(types: List<TypeStore>, ids: List<Long>): Map<TypeStore, Map<Long, List<ItemKey>>> {
        val sites = types.first().authors.sitesOf(ids)
        val bySource = sites.flatMap { (author, refs) -> refs.map { it to author } }.groupBy { it.first.source }
        val out = HashMap<TypeStore, MutableMap<Long, MutableList<ItemKey>>>()
        bySource.forEach { (source, accounts) ->
            val type = types.firstOrNull { it.source(source) != null } ?: return@forEach
            val s = type.source(source) ?: return@forEach
            val facet = authorFacetOf(s) ?: return@forEach
            val authors = accounts.associate { it.first.author to it.second }
            val groups = out.getOrPut(type) { HashMap() }
            s.items.itemsWith(facet, authors.keys).forEach { (account, items) ->
                items.mapTo(groups.getOrPut(authors.getValue(account)) { ArrayList() }) { ItemKey(source, it) }
            }
        }
        return out
    }

    private fun seriesItems(type: TypeStore, ids: List<Long>): Map<Long, List<ItemKey>> {
        val groups = type.series.worksOf(ids)
        val items = type.works.itemsOf(groups.values.flatten())
        return groups.mapValues { (_, works) -> works.flatMap { items[it].orEmpty() } }
    }

    /** The groups whose works' tops one portion reads: a bound on the memory, not a meaning. */
    private const val PORTION = 100
}
