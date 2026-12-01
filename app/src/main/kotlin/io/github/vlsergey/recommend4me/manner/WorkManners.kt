package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.filterId
import io.github.vlsergey.recommend4me.part.PartMark
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.vector.Vectors
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndex

/**
 * THE TOPS OF THE TEXTS OF THE WORKS A TURN OF THE STAGE TAKES ([Manners]), by their keys: of every work, its text the
 * one of its item that says the most and has a text, its language the work's as the index of the list holds it; of a
 * work whose text or language is other than its top was made of, the words counted anew ([WordTop.of]) and kept by its
 * number ([WorkTops]); of a work of no text now, of no word, or of no language, taken away. The texts read a few items
 * at a time.
 */
internal object WorkManners {

    /** The tops of the works of the [items] of the [type] made where their texts or languages changed; their items. */
    fun made(type: TypeStore, index: ListIndex, items: Collection<ItemKey>): Set<ItemKey> {
        val clusters = WorkClusters.of(type.links.groupsOf(items))
        val members = items.flatMap { clusters.fullestFirst(it) }.distinct()
        val numbers = type.works.worksOf(members)
        val hashes =
            members
                .groupBy({ it.source }, { it.id })
                .flatMap { (source, ids) ->
                    type.source(source)?.parts?.marks?.of(ids).orEmpty().map { (id, parts) ->
                        ItemKey(source, id) to hashOf(parts)
                    }
                }
                .toMap()
        // A work's text: the first of its items, the one that says the most first, that has one
        val textOf =
            items
                .mapNotNull { key ->
                    val work = numbers[key] ?: return@mapNotNull null
                    clusters.fullestFirst(key).firstOrNull { it in hashes }?.let { work to it }
                }
                .toMap()
        val languages = languagesOf(type, index, textOf.values)
        val wanted =
            textOf
                .mapNotNull { (work, item) ->
                    languages[item]?.let { work to (item to TopMade(it, hashes.getValue(item))) }
                }
                .toMap()
        val works = items.mapNotNull(numbers::get).distinct()
        val kept = type.mannerTops.works.of(works)
        val changed = HashSet<Long>()
        val todo = wanted.filter { (work, made) -> kept[work]?.made != made.second }
        todo.entries.groupBy({ it.value.first.source }, { it.key to it.value }).forEach { (source, own) ->
            val s = type.source(source) ?: return@forEach
            own.chunked(CHUNK).forEach { chunk ->
                val contents = s.parts.contentsOf(chunk.map { it.second.first.id })
                chunk.forEach { (work, made) ->
                    val top = contents[made.first.id]?.let { parts -> WordTop.of(parts.map { it.third }) }
                    // A text of no word: no top, as of no text
                    if (top != null || work in kept) {
                        type.mannerTops.works.write(work, top?.let { made.second }, top)
                        changed += work
                    }
                }
            }
        }
        (kept.keys - wanted.keys).forEach { work ->
            type.mannerTops.works.write(work, null, null)
            changed += work
        }
        return items.filter { numbers[it] in changed }.flatMapTo(HashSet()) { clusters.members(it) }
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
