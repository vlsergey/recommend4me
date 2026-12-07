package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.author.authorFacetOf
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.series.ItemSeries
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.vector.Vectors
import io.github.vlsergey.recommend4me.work.WorkClusters

/** The groups of works a manner is of: a normalized author's works, a normalized series' works. */
enum class MannerGroup {
    /** Of a normalized author, by the author's id. */
    AUTHOR,

    /** Of a normalized series, by the series' number. */
    SERIES,
}

/** A normalized author's or series' group of works: its kind and id. */
data class GroupRef(val kind: MannerGroup, val id: Long)

/**
 * THE TOPS OF THE NORMALIZED AUTHORS AND OF THE NORMALIZED SERIES, kept as properties of each ([GroupTopRepository],
 * owner, 2026-12-01): of every author the sum of the tops of all their works that have one, of every series of those of
 * its works, in whatever language. Made of the groups asked — of the works whose own tops changed ([Manners]), of the
 * groups whose lists of works changed ([GroupMannerChanges]) — each of what it holds now ([membersOf]): an author's
 * items found by the authors of the sites bound to them, a series' by the works kept of it
 * ([io.github.vlsergey.recommend4me.series.NormalizedSeriesRepository]); written where what it is made of changed (its
 * works, their texts, their languages), taken away of no work with a top. Everything read by keys, a work's top its
 * item's it is read by ([ItemTops.ofWorks]), in the order of their keys.
 */
internal object MannerGroups {
    /**
     * Of the groups made, how many tops were written or taken away, how many of them of authors, and every item whose
     * groups' tops did.
     */
    class Made(val groups: Int, val authors: Int, val dated: Set<ItemKey>) {
        companion object {
            val NONE = Made(0, 0, emptySet())
        }
    }

    /** The tops of the [groups] of the [type] made anew where what they hold changed. */
    fun refresh(type: TypeStore, groups: Set<GroupRef>): Made {
        if (groups.isEmpty()) return Made.NONE
        val members = membersOf(type, groups)
        val clusters = WorkClusters.of(type.links.groupsOf(members.values.flatten().distinct()))
        val stored =
            groups
                .groupBy({ it.kind }, { it.id })
                .flatMap { (kind, ids) ->
                    type.groupTops.madeOf(kind, ids).map { (id, made) -> GroupRef(kind, id) to made }
                }
                .toMap()
        val changed = HashSet<GroupRef>()
        members.entries.chunked(PORTION).forEach { portion ->
            val works = portion.associate { (group, items) -> group to items.map(clusters::representative).distinct() }
            val tops = type.mannerTops.items.ofWorks(clusters, works.values.flatten().distinct())
            works.forEach { (group, own) ->
                val kept = own.mapNotNull(tops::get).sortedWith(compareBy({ it.first.source }, { it.first.id }))
                val madeOf = madeOf(kept)
                if (madeOf == stored[group]) return@forEach
                val sum = madeOf?.let {
                    WordSums().also { sums -> kept.forEach { sums.add(it.second.top) } }.top(WordTop.WORDS)
                }
                type.groupTops.save(group.kind, group.id, madeOf, sum)
                changed += group
            }
        }
        return Made(
            changed.size,
            changed.count { it.kind == MannerGroup.AUTHOR },
            changed.flatMapTo(HashSet()) { members[it].orEmpty() },
        )
    }

    /**
     * What a group's top is made of, of the tops its works are read by [kept] — the items' they are of, in the order of
     * the items: a hash of how many words a group's top keeps, the items, their languages, texts and how many words
     * their tops keep — a top of the same text cut to fewer words is another — none of no top. A group whose top was
     * made of other is made again.
     */
    fun madeOf(kept: List<Pair<ItemKey, KeptTop>>): String? =
        kept
            .takeIf { it.isNotEmpty() }
            ?.let { found ->
                Vectors.hash(
                    "${WordTop.WORDS}|" +
                        found.joinToString(";") { (item, top) ->
                            "$item=${top.made.language}:${top.made.textHash}:${top.top.size}"
                        }
                )
            }

    /** The groups of the works of the [items] of the [type]: the authors every item of them names, their series. */
    fun ofItems(type: TypeStore, items: Collection<ItemKey>): Set<GroupRef> {
        val clusters = WorkClusters.of(type.links.groupsOf(items))
        val all = items.flatMapTo(LinkedHashSet()) { clusters.members(it) }
        return authorsOf(type, all).values.flatten().toSet() +
            ItemSeries.of(type, all).values.map { GroupRef(MannerGroup.SERIES, it) }
    }

    /**
     * Of the [items], the normalized authors each names, as groups: the site's values of those [read] already by source
     * not read again.
     */
    fun authorsOf(
        type: TypeStore,
        items: Collection<ItemKey>,
        read: Map<String, Map<Long, Map<String, List<String>>>> = emptyMap(),
    ): Map<ItemKey, Set<GroupRef>> {
        val out = HashMap<ItemKey, MutableSet<GroupRef>>()
        items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            val s = type.source(source) ?: return@forEach
            val facet = authorFacetOf(s) ?: return@forEach
            val named = (read[source] ?: s.items.facetsOf(ids)).mapValues { it.value[facet].orEmpty() }
            val bound = s.authors.bindingsOf(s.id, named.values.flatten())
            named.forEach { (id, authors) ->
                val own = authors.mapNotNull(bound::get)
                if (own.isNotEmpty())
                    out.getOrPut(ItemKey(source, id)) { HashSet() } += own.map { GroupRef(MannerGroup.AUTHOR, it) }
            }
        }
        return out
    }

    /**
     * The items every one of the [groups] holds now: of an author those naming the authors of the sites bound to them,
     * of a series those of its works kept; none of a group that is no more.
     */
    fun membersOf(type: TypeStore, groups: Set<GroupRef>): Map<GroupRef, List<ItemKey>> {
        val out = groups.associateWithTo(HashMap()) { ArrayList<ItemKey>() }
        val authors = groups.filter { it.kind == MannerGroup.AUTHOR }.map { it.id }
        type.authors.sitesOf(authors).forEach { (author, sites) ->
            sites.groupBy({ it.source }, { it.author }).forEach { (source, named) ->
                val s = type.source(source) ?: return@forEach
                val facet = authorFacetOf(s) ?: return@forEach
                s.items.itemsWith(facet, named).values.flatten().forEach {
                    out.getValue(GroupRef(MannerGroup.AUTHOR, author)) += ItemKey(source, it)
                }
            }
        }
        val ofSeries = groups.filter { it.kind == MannerGroup.SERIES }.associateBy { it.id }
        val worksOf = type.series.worksOf(ofSeries.keys)
        val itemsOf = type.works.itemsOf(worksOf.values.flatten())
        worksOf.forEach { (series, works) ->
            ofSeries[series]?.let { group -> out.getValue(group) += works.flatMap { itemsOf[it].orEmpty() } }
        }
        return out
    }

    /** The groups whose works' tops one portion reads: a bound on the memory, not a meaning. */
    private const val PORTION = 100
}
