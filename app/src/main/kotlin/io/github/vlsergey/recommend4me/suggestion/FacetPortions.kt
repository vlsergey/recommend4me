package io.github.vlsergey.recommend4me.suggestion

/**
 * THE WORKS OF A FACET'S PASS AS ITS SUGGESTER FITS ON THEM ([TaskPortions]): the [side] of its values alike for every
 * portion, the task of every portion made once ([portions]: [FacetPass.prepared]) at the first walk that needs them and
 * handed to every walk after, the inputs of its works read anew and put on the card at each ([FacetPass.withInputs]).
 * Of the [works] the user answered on alone: the model learns of the user's word, and a work the user said nothing of
 * teaches it nothing (user, 2026-11-19).
 *
 * Of the works the user answered on, what the user said of them, as the walks read them ([answered]): what the
 * calibration of the facet is learnt of — a few works, never every one.
 */
internal class FacetPortions(
    private val pass: FacetPass,
    private val side: ValueSide,
    /** The works the model learns of: those the user answered on of the facet ([answered]). */
    private val works: Collection<Long>,
    /** The task of every portion of the [works], made at the first walk that needs them. */
    private val portions: Lazy<List<FittingPortion>>,
) : TaskPortions {
    override val items: Int = works.size

    override val values: SuggestionTask = side.task()

    /**
     * What the user said of each work answered on of the facet: the values it has ([yes]) and has not ([no]); of a work
     * said all named, the values it has ([own]) — every other a no; the values the site gives it or its line names
     * ([examples], ascending).
     */
    private class Said(
        private val yes: IntArray,
        private val no: IntArray,
        private val own: IntArray?,
        private val examples: IntArray,
    ) {
        /** Whether the site gives the work the value [v] or its line names it. */
        fun named(v: Int): Boolean = examples.binarySearch(v) >= 0

        /** Whether the user said the work has the value [v]: null of a value the user said nothing of. */
        fun of(v: Int): Boolean? =
            when {
                v in yes -> true
                own?.let { v !in it } ?: (v in no) -> false
                else -> null
            }
    }

    /** What the user said of the works answered on, by the work's id, as the last walk read them. */
    private val said = HashMap<Long, Said>()

    override fun forEach(action: (SuggestionTask) -> Unit) =
        portions.value.forEach { portion ->
            pass.withInputs(portion) { data ->
                remember(data)
                action(data.task)
            }
        }

    /** What the user said of the works of a portion [data] answered on. */
    private fun remember(data: FacetData) {
        data.ids.forEachIndexed { i, id ->
            val yes = data.saidYes[i]
            val complete = data.complete[i]
            val no = if (complete) IntArray(0) else data.saidNo[i]
            if (yes.isNotEmpty() || no.isNotEmpty() || complete)
                said[id] =
                    Said(yes, no, if (complete) data.task.assigned[i] else null, data.task.examples[i].sortedArray())
            else said.remove(id)
        }
    }

    /**
     * Of what the folds of a fitting said of the values the user answered on ([held]), the answers the calibration is
     * learnt of ([Calibration]): a yes of a value the user said a work has, a no of one the user said it has not, of a
     * work all named every value it has not — not spread over the values' hierarchy.
     */
    fun answered(held: HeldOutScores): List<Answered> =
        held.items.indices.mapNotNull { k ->
            val v = held.values[k]
            said[held.items[k]]?.let { s ->
                s.of(v)?.let { yes -> Answered(side.values[v], held.scores[k], yes, s.named(v)) }
            }
        }
}
