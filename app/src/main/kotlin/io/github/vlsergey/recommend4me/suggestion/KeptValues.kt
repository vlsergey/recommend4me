package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.matrix.Matrix
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore

/**
 * THE VALUES A TASK OF THE MODEL KEPT IS SCORED AMONG ([FacetChain.scored]): the model's own ([keys] first, in its
 * order) and after them those the works are scored among that the model was not made of (owner, 2026-11-19: of the
 * pairings, the pairs of a work's own characters, which no dictionary lists) — of these their names' vectors ([names],
 * a row a value, the model's own rows nought) and their groups ([groupings]): what a suggester scores a value it was
 * not made of by ([io.github.vlsergey.recommend4me.suggestion.NewValues]). Of no new value no names, no groups: the
 * model knows every value.
 */
internal class KeptValues(val keys: List<String>, val names: Matrix?, val groupings: List<ValueGrouping>) {
    companion object {
        /**
         * The model's values [own] and those beyond them the works of [read] are scored among ([Vocabulary.beyondModel]
         * of the [vocabulary]), the names and groups of these read now — before the task is made with the database
         * refused.
         */
        fun of(
            store: SourceStore,
            facet: FacetDef,
            own: List<String>,
            read: WorksRead,
            vocabulary: Vocabulary?,
            encoder: TextEncoder,
        ): KeptValues {
            val known = own.toHashSet()
            val outside = vocabulary?.beyondModel ?: return KeptValues(own, null, emptyList())
            val beyond = read.ids.flatMapTo(LinkedHashSet()) { outside.of(it).orEmpty() }.filter { it !in known }
            return if (beyond.isEmpty()) KeptValues(own, null, emptyList())
            else withNew(store, facet, own, beyond, outside.side(beyond.toSet()), read, encoder)
        }

        /**
         * The model's values [own] and the [beyond] after them, of the dictionary's word on these read now — the texts
         * of their names and their groups ([side]).
         */
        private fun withNew(
            store: SourceStore,
            facet: FacetDef,
            own: List<String>,
            beyond: List<String>,
            side: Vocabulary,
            read: WorksRead,
            encoder: TextEncoder,
        ): KeptValues {
            val keys = own + beyond
            val corrections = read.corrections.values.flatten()
            val made =
                ValueNames.matrix(
                    store,
                    facet.key,
                    beyond,
                    ValueIndex(beyond),
                    corrections,
                    side.values,
                    encoder,
                    asKept = true,
                )
            val names = Matrix(keys.size, encoder.dim)
            beyond.indices.forEach { names.held.copy(made.held, made.row(it), names.row(own.size + it), encoder.dim) }
            return KeptValues(keys, names, side.groupings(keys))
        }
    }
}
