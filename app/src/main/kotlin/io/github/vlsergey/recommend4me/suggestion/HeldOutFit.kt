package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * THE PARAMETERS OF A LOGISTIC MODEL OVER AN OFFSET OF ITS OWN, drawn to nought by a penalty its own answers choose by
 * what they hold out: of answers `yes`, the log-odds `offset + Σ β·column`, the parameters most likely with Jeffreys'
 * prior (Firth 1993) and the penalty `λ·Σ β²`.
 * - JEFFREYS' PRIOR keeps every parameter finite where the most likely is not: of answers all of one word, as most of a
 *   value's few are, the most likely shift is infinite (2026-11-19: of author.today's tags of two yeses each, slopes of
 *   10⁷, every work given them).
 * - THE PENALTY `λ` by what the answers hold out — dealt into [FOLDS] folds by their places, each held out of a fit of
 *   the others —, by the one-standard-error rule: the strongest of those whose held-out loss is within the standard
 *   error of the least. Not the least alone: of a value of three yeses and twenty-seven noes the losses of the
 *   penalties beside one another were all but equal, and a refit of the same answers chose another, its chances 0.06
 *   and 0.11 by turns. None first, then the powers of ten from [FIRST_WEAKEST] to [FIRST_STRONGEST], and on past the
 *   strongest while it is chosen and the loss still changes by more than [SETTLED] — no bound set by hand — or till the
 *   next is beyond what a double holds ([LAST]). Of a single answer, which nothing tells apart from, Jeffreys' prior
 *   alone.
 *
 * A column whose numbers in a fit are all alike is left out of it, its parameter nought: the answers tell none of it —
 * but the first, the shift of a value, of a column not all nought.
 */
internal object HeldOutFit {
    fun of(columns: List<DoubleArray>, offset: DoubleArray, yes: BooleanArray): DoubleArray {
        val n = yes.size
        val all = IntArray(n) { it }
        val folds = minOf(FOLDS, n)
        if (folds < 2) return fit(columns, offset, yes, all, 0.0)
        val held = HashMap<Int, HeldLoss>()
        fun loss(k: Int) = held.getOrPut(k) { heldOut(columns, offset, yes, folds, lambdaOf(k)) }
        for (k in listOf(NONE) + (FIRST_WEAKEST..FIRST_STRONGEST)) loss(k)
        fun chosen(): Int {
            val least = held.values.minBy { it.mean }
            return held.filterValues { it.mean <= least.mean + least.error }.keys.max()
        }
        var k = chosen()
        while (k == held.keys.max() && k + 1 <= LAST && abs(loss(k + 1).mean - loss(k).mean) > SETTLED) k = chosen()
        return fit(columns, offset, yes, all, lambdaOf(chosen()))
    }

    /** The penalty of the power of ten [k]; none of [NONE]. */
    private fun lambdaOf(k: Int): Double = if (k == NONE) 0.0 else TEN.pow(k)

    /** The losses of every answer held out of a fit of the others at the penalty [lambda]. */
    private fun heldOut(
        columns: List<DoubleArray>,
        offset: DoubleArray,
        yes: BooleanArray,
        folds: Int,
        lambda: Double,
    ): HeldLoss {
        val loss = HeldLoss()
        for (f in 0 until folds) {
            val train = yes.indices.filter { it % folds != f }.toIntArray()
            val beta = fit(columns, offset, yes, train, lambda)
            for (i in yes.indices) {
                if (i % folds != f) continue
                var z = offset[i]
                for (j in columns.indices) z += beta[j] * columns[j][i]
                loss.add(1.0, SuggestionPairs.logLoss(Calibration.sigmoid(z), if (yes[i]) 1f else 0f))
            }
        }
        return loss
    }

    /**
     * The parameters of the answers [rows] alone at the penalty [lambda], Jeffreys' prior with it: of every column, its
     * parameter — nought of one the rows tell nothing of.
     */
    private fun fit(
        columns: List<DoubleArray>,
        offset: DoubleArray,
        yes: BooleanArray,
        rows: IntArray,
        lambda: Double,
    ): DoubleArray {
        val told =
            columns.indices.filter { j ->
                val c = columns[j]
                rows.any { c[it] != 0.0 } && (j == 0 || rows.any { abs(c[it] - c[rows[0]]) > SAME })
            }
        val out = DoubleArray(columns.size)
        if (told.isEmpty()) return out
        val problem = Problem(told.map { columns[it] }, offset, yes, rows, lambda)
        var beta = DoubleArray(told.size)
        var at = problem.state(beta)
        var step = 0
        var settled = false
        while (!settled && step++ < STEPS) {
            val delta = at.step()
            // No step longer than [MOST_STEP] on the scale of the log-odds: far from the most likely Firth's step
            // overshoots, and a fit came to a shift of -5400
            val longest = delta.maxOf { abs(it) }
            // Of a step not finite the information is all but singular, the answers telling no step: where it stands
            if (!longest.isFinite()) break
            var scale = if (longest > MOST_STEP) MOST_STEP / longest else 1.0
            var tried = problem.state(DoubleArray(beta.size) { beta[it] + scale * delta[it] })
            while (!tried.above(at) && scale > LEAST_SCALE) {
                scale /= 2
                tried = problem.state(DoubleArray(beta.size) { beta[it] + scale * delta[it] })
            }
            // Of no step that raises it, the most likely is where it stands
            val raised = tried.above(at)
            if (raised) {
                beta = tried.beta
                at = tried
            }
            settled = !raised || longest * scale < SETTLED
        }
        told.forEachIndexed { k, j -> out[j] = beta[k] }
        return out
    }

    /** The answers [rows] of the [columns] over the [offset], at the penalty [lambda]. */
    private class Problem(
        private val columns: List<DoubleArray>,
        private val offset: DoubleArray,
        private val yes: BooleanArray,
        private val rows: IntArray,
        private val lambda: Double,
    ) {
        /**
         * At [beta]: the objective — the log-likelihood, less the penalty, with half the log-determinant of the
         * information (Jeffreys' prior) —, and Firth's step of it.
         */
        fun state(beta: DoubleArray): State {
            val p = beta.size
            val chances = DoubleArray(rows.size)
            var likelihood = 0.0
            val info = Array(p) { i -> DoubleArray(p) { j -> if (i == j) 2 * lambda else 0.0 } }
            rows.forEachIndexed { r, n ->
                var z = offset[n]
                for (j in 0 until p) z += beta[j] * columns[j][n]
                likelihood -= if (yes[n]) softplus(-z) else softplus(z)
                val chance = Calibration.sigmoid(z)
                chances[r] = chance
                val w = chance * (1 - chance)
                for (i in 0 until p) for (j in 0..i) info[i][j] += w * columns[i][n] * columns[j][n]
            }
            for (i in 0 until p) for (j in 0 until i) info[j][i] = info[i][j]
            val factor = Cholesky(info)
            // Of an information no longer positive the parameters have gone where the answers tell nothing
            val objective =
                if (!factor.positive) Double.NEGATIVE_INFINITY
                else likelihood - lambda * beta.sumOf { it * it } + factor.halfLogDet
            // Firth's score: each answer's residual moved by its leverage towards one half
            val score = DoubleArray(p) { -2 * lambda * beta[it] }
            rows.forEachIndexed { r, n ->
                val chance = chances[r]
                val x = DoubleArray(p) { columns[it][n] }
                val leverage = chance * (1 - chance) * factor.quadratic(x)
                val residual = (if (yes[n]) 1.0 else 0.0) - chance + leverage * (HALF - chance)
                for (j in 0 until p) score[j] += residual * x[j]
            }
            return State(beta, objective, factor.solve(score))
        }
    }

    /** The parameters [beta], their [objective] and the step from them. */
    private class State(val beta: DoubleArray, private val objective: Double, private val delta: DoubleArray) {
        fun step(): DoubleArray = delta

        /**
         * Whether it raises the objective of [other]: of a finite objective alone — of columns that tell one another,
         * as a value's log-odds by the curves and the site's naming it, with no penalty, the information is singular
         * everywhere, its objective -∞, and a step of -∞ to -∞ taken for one that raised it walked the parameters to
         * 1e300 (2026-12-04, ficbook's characters, every work's card failing).
         */
        fun above(other: State): Boolean = objective.isFinite() && objective >= other.objective
    }

    /**
     * The Cholesky factor of a matrix [a], lower, row by row: [positive] whether it is; a pivot not above nought taken
     * for [TINY].
     */
    private class Cholesky(a: Array<DoubleArray>) {
        private val l: Array<DoubleArray> = Array(a.size) { DoubleArray(a.size) }

        var positive = true
            private set

        init {
            for (i in a.indices) for (j in 0..i) {
                var s = a[i][j]
                for (k in 0 until j) s -= l[i][k] * l[j][k]
                if (i == j && !(s > TINY)) positive = false
                l[i][j] = if (i == j) sqrt(s.coerceAtLeast(TINY)) else s / l[j][j]
            }
        }

        val halfLogDet: Double = l.indices.sumOf { ln(l[it][it]) }

        /** The [a]'s inverse times [b]. */
        fun solve(b: DoubleArray): DoubleArray {
            val n = b.size
            val z = DoubleArray(n)
            for (i in 0 until n) z[i] = (b[i] - (0 until i).sumOf { l[i][it] * z[it] }) / l[i][i]
            val x = DoubleArray(n)
            for (i in n - 1 downTo 0) x[i] = (z[i] - (i + 1 until n).sumOf { l[it][i] * x[it] }) / l[i][i]
            return x
        }

        /** `xᵀ a⁻¹ x`. */
        fun quadratic(x: DoubleArray): Double {
            val n = x.size
            var sum = 0.0
            val z = DoubleArray(n)
            for (i in 0 until n) {
                z[i] = (x[i] - (0 until i).sumOf { l[i][it] * z[it] }) / l[i][i]
                sum += z[i] * z[i]
            }
            return sum
        }
    }

    /** ln(1 + eᶻ), finite far from nought. */
    private fun softplus(z: Double) = if (z > 0) z + ln(1 + exp(-z)) else ln(1 + exp(z))

    private const val TEN = 10.0

    /** No penalty but Jeffreys' prior, among the powers of ten: below any. */
    private const val NONE = Int.MIN_VALUE

    /** How many folds the answers are dealt into. */
    private const val FOLDS = 5

    /** The powers of ten of the penalty tried first. */
    private const val FIRST_WEAKEST = -4
    private const val FIRST_STRONGEST = 4

    /** The farthest power of ten tried: a double holds it, its square too. */
    private const val LAST = 100

    /** The most of Firth's steps of one fit. */
    private const val STEPS = 100

    /** The longest step, on the scale of the log-odds. */
    private const val MOST_STEP = 5.0

    /** The least part of a step tried. */
    private const val LEAST_SCALE = 1e-6

    /** A change too small to tell: of the parameters a step, of the held-out loss a change. */
    private const val SETTLED = 1e-9

    /** Numbers so near one another they are one. */
    private const val SAME = 1e-9

    /** Firth's pull of a residual: towards one half. */
    private const val HALF = 0.5

    /** The least pivot of the factor. */
    private const val TINY = 1e-300
}
