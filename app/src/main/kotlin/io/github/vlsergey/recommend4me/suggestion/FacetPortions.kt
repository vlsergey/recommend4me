package io.github.vlsergey.recommend4me.suggestion

/**
 * THE WORKS OF A FACET'S PASS AS ITS SUGGESTER FITS ON THEM ([TaskPortions]): the [side] of its values alike for every
 * portion, the task of every portion made once ([portions]: [FacetPass.prepared]) before fitting and handed to every
 * walk after, the preloaded inputs put on the card at each ([FacetPass.eachWithInputs]). Of the works the user answered
 * on alone: the model learns of the user's word, and a work the user said nothing of teaches it nothing (user,
 * 2026-11-19).
 *
 * Of the works the user answered on, what the user said of them, as the walks read them ([answered]): what the
 * calibration of the facet is learnt of — a few works, never every one.
 */
internal class FacetPortions(
    private val pass: FacetPass,
    side: ValueSide,
    /** The task of every portion of the works, prepared before fitting. */
    private val portions: List<FittingPortion>,
) : TaskPortions {
    override val items: Int = pass.works.size

    override val values: SuggestionTask = side.task()

    override fun forEach(action: (SuggestionTask) -> Unit) =
        pass.eachWithInputs(portions) { _, data -> action(data.task) }

    fun answered(held: HeldOutScores): List<Answered> = answersOf(portions.map { it.data }, held)
}

/**
 * [WorkPasses.portionsOf] places distinct items in ascending order, also across portions. The plugin may hand scores
 * back in any order. Locate each run of one item's scores in the already prepared rows, preserving that order.
 */
internal fun answersOf(portions: List<FacetData>, held: HeldOutScores): List<Answered> {
    val ends = LongArray(portions.size) { portions[it].task.itemIds.last() }
    val out = ArrayList<Answered>()
    var start = 0
    while (start < held.items.size) {
        val id = held.items[start]
        var end = start + 1
        while (end < held.items.size && held.items[end] == id) end++
        val found = ends.binarySearch(id)
        val data = portions.getOrNull(if (found >= 0) found else found.inv())
        if (data != null) {
            val i = data.task.itemIds.binarySearch(id)
            if (i >= 0)
                for (k in start until end) {
                    val v = held.values[k]
                    val yes = data.answer(i, v) ?: continue
                    out += Answered(data.values[v], held.scores[k], yes, v in data.task.examples[i])
                }
        }
        start = end
    }
    return out
}

/** Direct answers alone. A complete field rules out every unassigned value. */
private fun FacetData.answer(i: Int, v: Int): Boolean? =
    when {
        v in saidYes[i] -> true
        if (complete[i]) v !in task.assigned[i] else v in saidNo[i] -> false
        else -> null
    }
