package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.abs

/**
 * EVERY VALUE'S OWN CALIBRATION ([Calibration]), learnt of its own answers alone (owner, 2026-12-04, #152: "all the
 * values must have their own independent parameters"): of each answer the log-odds `x` the facet's start gives its
 * score ([Calibration]: its curve, and over it the facet's own shift and weight of the site's naming a value, fitted
 * alike of every answer — [start]), whether the site gives the work the value or its line names it (`named`,
 * [Answered.named]), and the word, the log-odds of the value's chance `slope·x + shift + weight·named`. The three are
 * the value's own, and so is their penalty.
 *
 * THE START: the facet's — slope 1, shift 0, weight 0 over it —, what a value of no answer is chanced by. A value's
 * parameters are drawn to it by `λ` times the squares of their distances from it, `λ` the value's own, the strongest
 * whose loss its own answers hold out is within a standard error of the least ([HeldOutFit]) — of answers that agree
 * with the start a strong one, of answers that tell otherwise a weak one —, Jeffreys' prior with it: of answers all of
 * one word every parameter finite. Nothing of another value's answers moves it: of ficbook till 2026-12-04 a value's
 * shift was drawn to the facet's curve by a spread learnt of every value, and the weight of the site's naming a value
 * was the suggester's, one of the facet — "Марвел" given to every work at its answers' share of yes, a character the
 * site's line names exactly at 0.02. A parameter its answers cannot tell — the slope of answers of one log-odds, the
 * weight of answers all named or none — stays at the start.
 */
internal object ValueCalibrations {
    /**
     * Every value's own of the [answered], over the start — [x] the log-odds of an answer by the facet's start; none of
     * a value of no answer.
     */
    fun of(answered: List<Answered>, x: (Answered) -> Double): Map<String, Calibration.Shift> =
        answered
            .groupBy { it.value }
            .entries
            .parallelStream()
            .map { (value, own) -> value to own(own, x) }
            .toList()
            .toMap()

    /**
     * THE FACET'S START of every one of its [answers] over the log-odds [x] its curve gives them: its shift and its
     * weight of the site's naming a value, the slope one — the curve already the score's word, monotone. A slope of the
     * facet's own traded itself against the site's word where that word tells every answer: of answers yes where the
     * site names a value and no where it does not it came below nought, and a value not named on a work was 0.136 of
     * one fitting and 0.0004 of the next, of the same answers.
     */
    fun start(answers: List<Answered>, x: (Answered) -> Double): Calibration.Shift {
        val xs = DoubleArray(answers.size) { x(answers[it]) }
        val named = DoubleArray(answers.size) { if (answers[it].named) 1.0 else 0.0 }
        val yes = BooleanArray(answers.size) { answers[it].yes }
        val columns = listOfNotNull(DoubleArray(answers.size) { 1.0 }, named.takeIf(::varies))
        val beta = HeldOutFit.of(columns, xs, yes)
        return Calibration.Shift(1.0, beta[0], if (varies(named)) beta[1] else 0.0)
    }

    /** A value's own of its [answers]. */
    private fun own(answers: List<Answered>, x: (Answered) -> Double): Calibration.Shift {
        val xs = DoubleArray(answers.size) { x(answers[it]) }
        val named = DoubleArray(answers.size) { if (answers[it].named) 1.0 else 0.0 }
        val yes = BooleanArray(answers.size) { answers[it].yes }
        // The columns its answers tell: the shift always, the slope of log-odds that differ, the weight of answers
        // named and not
        val columns = listOfNotNull(DoubleArray(answers.size) { 1.0 }, xs.takeIf(::varies), named.takeIf(::varies))
        val beta = HeldOutFit.of(columns, xs, yes)
        var k = 1
        val slope = if (varies(xs)) 1 + beta[k++] else 1.0
        val weight = if (varies(named)) beta[k] else 0.0
        return Calibration.Shift(slope.coerceAtLeast(LEAST_SLOPE), beta[0], weight)
    }

    /** Whether the [column]'s numbers are not all alike: a parameter of it is told by the answers. */
    private fun varies(column: DoubleArray): Boolean = column.any { abs(it - column[0]) > SAME }

    /** The least slope: a higher score is never the lower chance. */
    private const val LEAST_SLOPE = 1e-3

    /** Numbers so near one another they are one. */
    private const val SAME = 1e-9
}
