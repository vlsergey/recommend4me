package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndex
import io.github.vlsergey.recommend4me.worklist.TakenWork
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import io.github.vlsergey.recommend4me.worklist.languageFilter

/**
 * THE TOPS OF THE TEXTS OF THE ITEMS A TURN OF THE STAGE TAKES ([Manners]), by their keys (owner, 2026-12-07: "the tops
 * are kept of the original work, not of the normalized one"): of every item, its own text, its language the work's as
 * the index of the list holds it — none of one not known yet; of an item whose chapters changed since the stage last
 * did it, as their dates tell ([TakenWork.changed]; owner, 2026-12-09: "whether anything is to be updated is to be
 * tracked by dates"), the words counted anew ([WordTop.of]), of the others the top kept; every one kept by its key
 * ([ItemTops]) with its language now; of an item of no text now, or of no word, taken away. The texts read a few items
 * at a time.
 */
internal object WorkManners {

    /**
     * The tops of the items of the [works] of the [type] made: counted anew of those whose chapters changed, every one
     * kept with its language now. Ignore an unchanged language even if the list has a more recent date for it.
     */
    fun made(type: TypeStore, index: ListIndex, works: List<TakenWork>): ItemTopChanges {
        val items = works.map { it.key }
        val counted = HashMap<ItemKey, WordTop?>()
        works
            .filter { WorkDatum.ITEM_CHAPTER_TEXTS in it.changed }
            .groupBy({ it.key.source }, { it.key.id })
            .forEach { (source, ids) ->
                val s = type.source(source) ?: return@forEach
                ids.chunked(CHUNK).forEach { chunk ->
                    val contents = s.parts.contentsOf(chunk, TextForm.NORMALIZED)
                    // A text of no word: no top, as of no text
                    chunk.forEach { id ->
                        counted[ItemKey(source, id)] = contents[id]?.let { parts -> WordTop.of(parts.map { it.third }) }
                    }
                }
            }
        return type.mannerTops.items.update(items, counted, languagesOf(type, index, items))
    }

    /**
     * The language of the work of every one of the [items] as the index of the list holds it — the site's, the model's
     * kept, the user's word on top (owner, 2026-12-01: "the language of the work's field") —, its first; none of a work
     * of no language.
     */
    fun languagesOf(type: TypeStore, index: ListIndex, items: Collection<ItemKey>): Map<ItemKey, String> {
        val filters =
            items
                .map { it.source }
                .distinct()
                .mapNotNull { source ->
                    type.source(source)?.languageFilter()?.let { source to it }
                }
                .toMap()
        return ListFacetValues.firstOf(index, items, filters)
    }

    /** The items whose texts are read at once: memory, not meaning. */
    private const val CHUNK = 50
}
