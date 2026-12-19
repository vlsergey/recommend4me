package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.source.SourceStore

/**
 * WHAT THE USER SAID OF THE WORKS OF A SOURCE, read once for a pass over its facets and handed to every facet of it
 * ([FacetPass.said]): every answer on the values and every facet said all named ([answers]), and the works graded or
 * marked of interest ([rated]) — read of every work of the source once a pass, not two and three times a facet (owner,
 * 2026-11-21: "remove the repeats").
 */
internal class UserWord(val answers: Answers, val rated: Set<Long>) {

    /**
     * The works the user answered on of the facet [facet] — a value said it has or has not, or its values said all
     * named: what its model learns of.
     */
    fun answered(facet: String): Set<Long> {
        val said = HashSet<Long>()
        answers.all.forEach { if (it.facet == facet) said += it.itemId }
        answers.complete.forEach { (id, facets) -> if (facet in facets) said += id }
        return said
    }

    companion object {
        /** What the user said of every work of the [store], read now, whole by what [reads]. */
        fun of(reads: WholeReads, store: SourceStore): UserWord =
            UserWord(
                Answers.every(reads, store),
                store.ratings.all().mapTo(HashSet()) { it.itemId }.apply { addAll(store.interest.all().keys) },
            )
    }
}
