package io.github.vlsergey.recommend4me.suggestion

import java.util.IdentityHashMap

/**
 * WHAT A WORK IS SHOWN WITH BESIDES WHAT IT IS TOLD OF ([ShownChances.keep]): every value likely, and the likeliest of
 * the rest, likely or not, to make at least [ModelValues.OFFERED] — chosen of its row by the suggester
 * ([SuggestionScores.shown]). Of a facet of tags, of every group of them alike (owner, 2026-12-12: the rules of the
 * candidates are of the groups, not of all the tags at once): so many of each group, the suggester asked of the values
 * of one group at a time — the values of a group one array for every work of the same values, chosen together.
 */
internal object OpenChoice {

    /** What a work is shown with besides: the [values] of the task, and their [scores]. */
    class Opened(val values: IntArray, val scores: FloatArray)

    /**
     * Of each of [rows], of its values [columns] (null: every value), none of its [closed], what it is shown with
     * besides — the likely above [likely] of each value (null: the suggester's half) and the likeliest others — of
     * every value of [data] at once, or of a facet of tags ([groups]: the group of each value by the tag's number), of
     * each group apart. A value of no group told — a tag merged since the model was fitted — is of a group of its own.
     */
    fun of(
        scores: SuggestionScores,
        data: FacetData,
        rows: IntArray,
        columns: List<IntArray?>,
        closed: List<IntArray>,
        likely: FloatArray?,
        groups: Map<Long, String>?,
    ): List<Opened> {
        if (groups == null) return opened(scores.shown(rows, columns, closed, ModelValues.OFFERED, likely), columns)
        val parts = partsOf(data, groups)
        val choice = ChoiceRows(rows, closed, likely)
        val chosen = parts.map { part -> ofPart(scores, choice, columns, part) }
        return together(chosen, rows.size)
    }

    /** Keep group order and the order within each group, without boxing every value and score. */
    fun together(chosen: List<List<Opened>>, count: Int): List<Opened> =
        List(count) { row ->
            val size = chosen.sumOf { it[row].values.size }
            val values = IntArray(size)
            val scores = FloatArray(size)
            var offset = 0
            for (group in chosen) {
                val part = group[row]
                part.values.copyInto(values, offset)
                part.scores.copyInto(scores, offset)
                offset += part.values.size
            }
            Opened(values, scores)
        }

    /**
     * Of each of [rows], what it is shown with besides of the values of one group ([part], ascending): its [columns]
     * kept to those of the group, one array of several rows kept to one array of them.
     */
    private fun ofPart(
        scores: SuggestionScores,
        choice: ChoiceRows,
        columns: List<IntArray?>,
        part: IntArray,
    ): List<Opened> {
        val inPart = BooleanArray(part.maxOrNull()?.plus(1) ?: 0).also { inPart -> part.forEach { inPart[it] = true } }
        val kept = IdentityHashMap<IntArray, IntArray>()
        val ofPart = columns.map { c ->
            c?.let { kept.getOrPut(it) { it.filter { v -> v < inPart.size && inPart[v] }.toIntArray() } } ?: part
        }
        return opened(scores.shown(choice, ofPart, ModelValues.OFFERED), ofPart)
    }

    /** What [shown] chose of each row, its places among its [columns] made the values they are of. */
    private fun opened(shown: List<Shown>, columns: List<IntArray?>): List<Opened> = shown.mapIndexed { r, s ->
        val c = columns[r]
        Opened(IntArray(s.places.size) { k -> c?.get(s.places[k]) ?: s.places[k] }, s.scores)
    }

    /** The values of [data] by their groups, each ascending: a value not a tag of the [groups], of a group of none. */
    private fun partsOf(data: FacetData, groups: Map<Long, String>): List<IntArray> =
        data.values.indices.groupBy { v -> data.keyOf(v)?.tag?.let(groups::get) }.values.map { it.toIntArray() }
}
