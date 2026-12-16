package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * WHICH PENALTIES ([Penalty]) A FITTING OF THE BILINEAR SUGGESTER TRIES, AND WHICH IT KEEPS ([PortionFitting]): every
 * one by what its folds held out, none set by hand and none bounded.
 *
 * KEPT ([kept]): by the one-standard-error rule (Breiman et al.) — of the penalties that hold out no worse than the
 * best by more than its standard error, the strongest, its two parts summed, of two alike the one of the stronger
 * shared part: the data cannot tell them apart, and the stronger guesses less where an item is unlike those it learnt
 * from — its error never below what a held-out loss can tell ([RESOLUTION]). Gone on from the state fitted last, its
 * penalty stays while it is among them: what the data cannot tell apart moves nothing. Till 2026-12-04 (#152) it moved:
 * every refit tried the last penalty and a step of ten beside it, the loss flat there, the stronger step was within the
 * error and kept, and the next refit went a step further — ficbook's universes came to λ = 1e38, its characters to
 * 1e19, every work scored alike, "Марвел" given to every work and a character the site's line names exactly at 0.02.
 *
 * TRIED ([first], [ownAlong], [beyond]): from scratch both parts alike along the grid, every one in one descent, then
 * the value's own along it at the shared one kept; gone on from the state fitted last, its penalty and the four a step
 * of ten beside it — the choice moves with the data, a step at a time —, and the strongest of the grid besides, whose
 * model is all but the base rate: of a choice gone where every model held out worse than it — the descent over the
 * portions overshooting at the weak penalties — the next is the strongest, and the refits walk back from there
 * (2026-11-19: of author.today's tags λ = 1e-7 chosen of 1e-6 and 1e-7 at a held-out loss of 0.42, a hundred times the
 * base rates', every refit after the same). A last penalty out of the grid has the grid tried again, as from scratch: a
 * step at a time it would take the refits tens of steps back. And past the edge of whatever was tried: a penalty kept
 * at its edge that holds out better than the one inside it by more than its standard error has the next beyond it
 * tried, and on, till the held-out loss changes by less — a penalty past it decides nothing the data can tell — or the
 * next is beyond what single precision, the loss's, holds (owner, 2026-12-03: no strongest penalty set by hand;
 * ficbook's and aff's tags had chosen 10, the edge of the grid).
 */
internal object PenaltyChoice {
    /**
     * Where a fitting from scratch begins: the powers of ten from 10 down to 1e-7, both parts alike — every one in one
     * descent, its models side by side in one product. Not a bound — past either edge the choice goes on ([beyond]) —
     * but the span the facets chose in till 2026-12-03, so that a fitting rarely needs a descent more. Every one down
     * to the weakest: the held-out loss is not a valley — the characters' was flat from 10 to 0.1, worse at 0.01 and
     * least at 1e-4 — and a search stopped at the first rise never reaches the better side of it.
     */
    private const val STRONGEST = 1
    private const val WEAKEST = -7
    private val GRID = (STRONGEST downTo WEAKEST).toList()

    /** The steps a penalty moves by apart: the shared part, the value's own. */
    private val APART = listOf(Penalty.Step(1, 0), Penalty.Step(0, 1))

    /**
     * Every step a penalty moves by past the edge ([pastTheEdge]): apart, and both parts together, as from scratch they
     * are tried first; none beyond what single precision holds.
     */
    private val STEPS =
        (APART + Penalty.Step(1, 1)).map { step ->
            GridStep<Penalty>(
                { (it + step).takeIf(Penalty::representable) },
                { (it - step).takeIf(Penalty::representable) },
            )
        }

    /** The order of the penalties' strength: both parts summed, then the shared. */
    private val STRENGTH = compareBy<Penalty>({ it.shared + it.own }, { it.shared })

    /**
     * The penalties tried first: from scratch, both alike along the grid; gone on from the [last] one, beside it — and
     * the grid besides of a last one out of it.
     */
    fun first(last: Penalty?): List<Penalty> {
        val grid = GRID.map { Penalty(it, it) }
        val l = last ?: return grid
        val inGrid = listOf(l.shared, l.own).all { it in WEAKEST..STRONGEST }
        val near = listOf(l) + beside(l) + Penalty(STRONGEST, STRONGEST)
        return (if (inGrid) near else near + grid).distinct().filter { it.representable }
    }

    /** From scratch, the penalties tried after the [first]: the value's own along the grid at the shared one [kept]. */
    fun ownAlong(kept: Penalty): List<Penalty> = GRID.map { Penalty(kept.shared, it) }.filter { it != kept }

    /**
     * The penalty kept of those [held] out, by the one-standard-error rule: the [last] one kept while it is within the
     * error of the best.
     */
    fun kept(held: Map<Penalty, Bilinear.Held>, last: Penalty?): Penalty {
        val least = held.values.minBy { it.mean }
        val within = held.filterValues { it.mean <= least.mean + errorOf(least) }.keys
        return if (last != null && last in within) last else within.maxWith(STRENGTH)
    }

    /**
     * The penalties past the edge of those [held] out, to be tried next ([pastTheEdge]): beyond the one kept (gone on
     * from the [last]), of every step along which it is the last tried and holds out better than the one inside it by
     * more than its standard error; none when the choice is settled.
     */
    fun beyond(held: Map<Penalty, Bilinear.Held>, last: Penalty?): List<Penalty> =
        pastTheEdge(kept(held, last), held.keys, { held.getValue(it).mean }, { errorOf(held.getValue(it)) }, STEPS)

    /**
     * The standard error of what a penalty [held] out, never below what a held-out loss can tell ([RESOLUTION]): of
     * losses nearer than that the data cannot tell the penalties apart, and the one-standard-error rule takes the
     * strongest of them.
     */
    private fun errorOf(held: Bilinear.Held) = max(held.error, RESOLUTION)

    /**
     * The least difference of held-out losses that tells two penalties apart: the loss of a chance off certainty by the
     * precision of half a float, 2⁻¹¹ — what a model's chances are kept to (16 bits). Nearer, two losses differ by the
     * order their sums were taken in, not by the data: of the twelve works of a pilot and a captain, alike but for
     * their numbers, the pairings' losses of every weak penalty held out 1e-10 apart, λᵥ = 100 kept over 10 by 4e-16,
     * and the scenario's work was given its pairing or not by the run (2026-12-16).
     */
    private val RESOLUTION = -ln(1.0 - 2.0.pow(-HALF_PRECISION_BITS))

    /** The bits of the precision of half a float, its 10 bits of the fraction and the one implied, rounded to. */
    private const val HALF_PRECISION_BITS = 11

    /** The penalties a step of ten beside the one [kept], each part apart: the next refit's to try. */
    fun beside(kept: Penalty): List<Penalty> = APART.flatMap { listOf(kept + it, kept - it) }
}
