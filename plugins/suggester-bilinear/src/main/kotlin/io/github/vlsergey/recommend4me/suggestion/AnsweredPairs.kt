package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.GrowingInts

/**
 * THE PAIRS THE USER ANSWERED ON of a portion of the items: of every item its confirmed and its rejected values
 * ([SuggestionTask.confirmed], [SuggestionTask.rejected]) — each pair once, the items ascending, the values of an item
 * ascending. Every pair is scored by the model kept, which scores an item fitted on by the fold that held it out
 * ([ScoredPortions]): what the application calibrates the facet's chances by ([HeldOutScores]).
 */
internal class AnsweredPairs(val items: IntArray, val values: IntArray) {
    val size: Int
        get() = items.size

    companion object {
        /** The answered pairs of [task] of its [m] values. */
        fun of(task: SuggestionTask, m: Int): AnsweredPairs {
            // None boxed: of a facet every work is answered on, a million pairs and more
            val items = GrowingInts()
            val values = GrowingInts()
            for (i in 0 until task.itemCount) {
                val answered = (task.confirmed[i] + task.rejected[i]).also { it.sort() }
                var last = -1
                for (v in answered) {
                    if (v < 0 || v >= m || v == last) continue
                    items += i
                    values += v
                    last = v
                }
            }
            return AnsweredPairs(items.toArray(), values.toArray())
        }
    }
}
