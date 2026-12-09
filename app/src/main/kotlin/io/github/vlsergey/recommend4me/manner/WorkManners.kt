package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.filterId
import io.github.vlsergey.recommend4me.part.PartMark
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.vector.Vectors
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndex

/**
 * THE TOPS OF THE TEXTS OF THE ITEMS A TURN OF THE STAGE TAKES ([Manners]), by their keys (owner, 2026-12-07: "the tops
 * are kept of the original work, not of the normalized one"): of every item, its own text, its language the work's as
 * the index of the list holds it — none of one not known yet; of an item whose text or language is other than its top
 * was made of, the words counted anew ([WordTop.of]) and kept by its key ([ItemTops]); of an item of no text now, or of
 * no word, taken away. The texts read a few items at a time.
 */
internal object WorkManners {

    /**
     * The tops of the [items] of the [type] made where their texts or languages changed; every item of the works of
     * those whose tops did: a work is read by the top of one of its items ([ItemTops.ofWorks]).
     */
    fun made(type: TypeStore, index: ListIndex, items: Collection<ItemKey>): Set<ItemKey> {
        val own = items.distinct()
        val hashes =
            own.groupBy({ it.source }, { it.id })
                .flatMap { (source, ids) ->
                    type.source(source)?.parts?.marks?.of(ids).orEmpty().map { (id, parts) ->
                        ItemKey(source, id) to hashOf(parts)
                    }
                }
                .toMap()
        val languages = languagesOf(type, index, hashes.keys)
        val wanted = hashes.mapValues { (item, hash) -> TopMade(languages[item], hash) }
        val kept = type.mannerTops.items.of(own)
        val changed = HashSet<ItemKey>()
        val todo = wanted.filter { (item, made) -> kept[item]?.made != made }
        todo.entries.groupBy({ it.key.source }, { it.key to it.value }).forEach { (source, mine) ->
            val s = type.source(source) ?: return@forEach
            mine.chunked(CHUNK).forEach { chunk ->
                val contents = s.parts.contentsOf(chunk.map { it.first.id }, TextForm.NORMALIZED)
                chunk.forEach { (item, made) ->
                    val top = contents[item.id]?.let { parts -> WordTop.of(parts.map { it.third }) }
                    // A text of no word: no top, as of no text
                    if (top != null || item in kept) {
                        type.mannerTops.items.write(item, top?.let { made }, top)
                        changed += item
                    }
                }
            }
        }
        (kept.keys - wanted.keys).forEach { item ->
            type.mannerTops.items.write(item, null, null)
            changed += item
        }
        if (changed.isEmpty()) return emptySet()
        val clusters = WorkClusters.of(type.links.groupsOf(changed))
        return changed.flatMapTo(HashSet()) { clusters.members(it) }
    }

    /**
     * The language of the work of every one of the [items] as the index of the list holds it — the site's, the model's
     * kept, the user's word on top (owner, 2026-12-01: "the language of the work's field") —, its first; none of a work
     * of no language.
     */
    fun languagesOf(type: TypeStore, index: ListIndex, items: Collection<ItemKey>): Map<ItemKey, String> {
        val values = ListFacetValues.of(index, items)
        return items
            .mapNotNull { key ->
                val s = type.source(key.source) ?: return@mapNotNull null
                val facet = s.schema.facet(StandardLanguages.KEY) ?: return@mapNotNull null
                values[key]?.get(filterId(s, facet))?.firstOrNull()?.let { key to it }
            }
            .toMap()
    }

    /** What the texts of an item's parts are, of their hashes and its key: its top is made again when it changes. */
    fun hashOf(parts: List<PartMark>): String = Vectors.hash(parts.joinToString("\n") { "${it.partId}:${it.hash}" })

    /** The items whose texts are read at once: memory, not meaning. */
    private const val CHUNK = 50
}
