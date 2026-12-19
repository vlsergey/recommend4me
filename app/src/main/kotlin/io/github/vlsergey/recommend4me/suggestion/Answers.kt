package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.source.SourceStore

/**
 * THE USER'S ANSWERS ON THE FACETS OF THE WORKS AN OPERATION READS, as the dictionaries of the facets read them: every
 * answer by its work ([byItem]), and the facets said whole ([complete]). Of a pass, those it read already
 * ([WorksRead.answers]) — a dictionary of every facet read them of the file again, some of them twice and three times a
 * facet.
 */
internal class Answers(val byItem: Map<Long, List<FacetCorrection>>, val complete: Map<Long, Set<String>>) {
    /** Every answer, one work after another: made once, the dictionaries of several facets reading it. */
    val all: List<FacetCorrection> = byItem.values.flatten()

    /** Only this portion's rows, in item order. Reuse the answers as they stood when this pass began. */
    fun portion(ids: Collection<Long>, site: Map<Long, Map<String, List<String>>>): EveryItemFacets {
        val values = LinkedHashMap<Long, List<FacetCorrection>>()
        val whole = LinkedHashMap<Long, Set<String>>()
        for (id in ids) {
            byItem[id]?.let { values[id] = it }
            complete[id]?.let { whole[id] = it }
        }
        return EveryItemFacets(site, values, whole)
    }

    companion object {
        /** Of the works [ids], read now by their keys. */
        fun of(store: SourceStore, ids: Collection<Long>): Answers =
            Answers(store.corrections.facetsOf(ids), store.corrections.completeOf(ids))

        /** Of every work of the [store], read whole by what [reads]. */
        fun every(reads: WholeReads, store: SourceStore): Answers =
            Answers(store.corrections.allFacets(reads).groupBy { it.itemId }, store.corrections.allComplete())
    }
}
