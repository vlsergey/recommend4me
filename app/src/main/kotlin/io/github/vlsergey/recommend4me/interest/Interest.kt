package io.github.vlsergey.recommend4me.interest

import io.github.vlsergey.recommend4me.item.ItemKey

/**
 * WHETHER A WORK IS INTERESTING AT ALL — beside how good it is, not instead of it: a work the model would grade 10 may
 * be of no interest to the user. The user marks one of three levels ([LEVELS]: not interesting, neutral, interesting;
 * owner, 2026-12-14: "instead of two marks make three, the middle neutral"). Its interest is of 0..1: not interesting
 * 0, interesting 1, and the neutral where the model of interest places it (owner: "what the neutral is, the model is to
 * work out itself"). The list sorted by the formula puts the works by the prediction times the interest.
 *
 * What the user said decides — the mark alone: a grade says nothing of interest, and a mark nothing of the grade (the
 * user's rule: what was once taken over from the grades stays as marks, nothing is taken over by itself). Every other
 * work has the interest the model of interest places it at, or none without one.
 */
object Interest {
    /** The lowest level: not interesting. */
    const val DULL = 1

    /** The middle level: neither drawing nor pushing away. */
    const val NEUTRAL = 2

    /** The highest level: interesting. */
    const val INTERESTING = 3

    /** Every level of interest the user marks, the lowest first. */
    val LEVELS = DULL..INTERESTING

    /**
     * The interest the list sorts by, 0..1: of the [level] the user marked, not interesting 0, interesting 1, neutral
     * the [neutral] place the model of interest learnt of the neutral works; of none marked — or neutral of a model
     * that learnt no neutral work —, the model's [modelled] of the work; none without a model.
     */
    fun of(level: Int?, modelled: Double?, neutral: Double?): Double? =
        when (level) {
            DULL -> 0.0
            INTERESTING -> 1.0
            NEUTRAL -> neutral ?: modelled
            else -> modelled
        }

    /**
     * What the list sorted by the formula sorts by: the [score] times the [interest] — the score as the scale shows it,
     * below its 0 a 0: an interest multiplying a negative score would put the more interesting work lower; the interest
     * within 0..1 — or the score alone without an interest.
     */
    fun expected(score: Double, interest: Double?): Double =
        if (interest != null) score.coerceAtLeast(0.0) * interest.coerceIn(0.0, 1.0) else score
}

/**
 * The mark of interest of a work of a content type changed: the user marked or unmarked it — or its item now stands
 * under the mark of another work it was [merged] with.
 */
data class WorkInterestChangeEvent(val type: String, val items: List<ItemKey>, val merged: Boolean)
