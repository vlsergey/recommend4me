package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * A PORTION OF A FACET'S FITTING, ITS TASK MADE ONCE AND HANDED TO EVERY WALK OVER IT (owner, 2026-12-12: held in the
 * memory for one fitting, data made and handed down, no store looked up by a key) — of ficbook's languages a walk read
 * its works whole of the database again, 1.1 s a portion of a second's work. Its task of the value side of the pass
 * without the inputs of its works ([data]: [FacetData.withoutInputs]), those read anew at every walk
 * ([FacetPass.eachWithInputs]): the vectors of every portion are not held, they would fill the memory. And the facet's
 * own drafts of its works ([drafts]): what the chances its model makes of them are put over ([ShownChances.keep]).
 */
internal class FittingPortion(val data: FacetData, private val drafts: Map<Long, Map<ValueKey, Chance>>) {
    /** The chances the [facet]'s own of the portion are put among: its drafts alone, what of them is read after. */
    fun drafted(facet: String): MadeChances =
        MadeChances().also { made -> drafts.forEach { (id, chances) -> made[id] = hashMapOf(facet to chances) } }

    companion object {
        /** The portion of the task [data] — its inputs let go — of the [facet], of the chances [made] before it. */
        fun of(data: FacetData, facet: String, made: WorkChances) =
            FittingPortion(
                data.withoutInputs(),
                data.ids.mapNotNull { id -> made[id]?.get(facet)?.let { id to it } }.toMap(),
            )
    }
}
