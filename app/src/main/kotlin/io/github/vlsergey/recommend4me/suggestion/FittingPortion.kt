package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.value.ValueKey

/** A task, its own drafts and its preloaded input rows, scoped to one fitting of one field. */
internal class FittingPortion(
    val data: FacetData,
    private val drafts: Map<Long, Map<ValueKey, Chance>>,
    val inputs: PreloadedInputs,
) {
    /** The chances the [facet]'s own of the portion are put among: its drafts alone, what of them is read after. */
    fun drafted(facet: String): MadeChances =
        MadeChances().also { made -> drafts.forEach { (id, chances) -> made[id] = hashMapOf(facet to chances) } }
}
