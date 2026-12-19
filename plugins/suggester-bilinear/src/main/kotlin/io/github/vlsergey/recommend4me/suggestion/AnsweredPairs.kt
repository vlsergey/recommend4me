package io.github.vlsergey.recommend4me.suggestion

/** Confirmed and rejected columns of one row, once each in ascending order. */
internal object AnsweredPairs {
    inline fun each(task: SuggestionTask, i: Int, m: Int, take: (Int) -> Unit) {
        val answered = task.confirmed[i] + task.rejected[i]
        answered.sort()
        var last = -1
        for (v in answered) {
            if (v < 0 || v >= m || v == last) continue
            take(v)
            last = v
        }
    }
}
