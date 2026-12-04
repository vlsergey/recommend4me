package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import java.util.concurrent.CancellationException
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(PortionFitting::class.java)

/**
 * ONE FITTING OF THE BILINEAR MODEL ([BilinearSuggester]) OVER THE PORTIONS OF A FACET'S ITEMS, as its walks go: from
 * scratch a walk to see the items ([Survey]) — gone on from the [last] state its layout's blocks and scales kept, no
 * such walk, unless the items have a block it does not know ([UnknownBlock]) —; the walks of the descent of every
 * penalty's every fold together ([Descent]), and of the penalties tried after them ([PenaltyChoice]); the penalty
 * chosen by the held-out losses of the descents' last walks; a last walk to score every item by the model kept
 * ([ScoredPortions]). Of the products on the [card] when there is one; [stop] asked between the steps.
 */
internal class PortionFitting(
    private val portions: TaskPortions,
    private val last: FittedBilinear?,
    private val card: Cublas?,
    private val stop: () -> Boolean,
) {
    private val values = portions.values
    private val folds = BilinearSuggester.FOLDS
    private val rank = BilinearSuggester.RANK

    private val started = System.currentTimeMillis()

    /** Where the descent's products were made, and where its time went: as the log tells them. */
    private var where = ""
    private var timing = ""

    /** The walks over the portions: as the log tells them. */
    private var walks = 0

    /** The state fitted; null when no item fitted on has a value of the facet. */
    fun fitted(): FittedBilinear? {
        // The layout's scales are of every item: seen in a walk of their own, unless the last state's layout knows
        // every block of the items — seen as the descent's first walk reads them: the value side has no item, and
        // tells no block. Its blocks and their scales kept, the typical lengths moving little with a few works more
        val known = last?.design?.let { Design.of(values, it.blocks) }
        if (known != null)
            try {
                val plan = Plan.goneOn((portions.items + TaskPortions.MOST - 1) / TaskPortions.MOST, portions.items)
                walks = 1
                return searched(known, null, plan, plan)?.let { kept(known, it) }
            } catch (e: UnknownBlock) {
                log.info("{}: the items seen anew", e.message)
                walks = 1
            }
        val survey = Survey.of(portions, stop)
        val plan = Plan.fromScratch(survey.portions, portions.items)
        walks += 2
        val onward = Plan.goneOn(survey.portions, portions.items)
        val searched = if (survey.assigned == 0) null else searched(survey.design, survey, plan, onward)
        return searched?.let { kept(survey.design, it) }
    }

    /**
     * Every penalty the choice tries ([PenaltyChoice]) descended on the [design]: the first ones by the [plan] — from
     * the [survey]'s start from scratch, else from the last state's weights —, every one after them by the [onward]
     * plan from the weights of the one nearest it tried already; null when no item has a value of the facet.
     */
    private fun searched(design: Design, survey: Survey?, plan: Plan, onward: Plan): List<Tried>? {
        fun more(tried: List<Tried>, penalties: List<Penalty>) =
            descended(design, survey, penalties, onward, tried)?.let { tried + it }
        var tried = descended(design, survey, PenaltyChoice.first(last?.penalty), plan, emptyList())
        if (last == null) tried = tried?.let { more(it, PenaltyChoice.ownAlong(PenaltyChoice.kept(heldOf(it), null))) }
        var beyond = tried?.let { PenaltyChoice.beyond(heldOf(it), last?.penalty) }.orEmpty()
        while (tried != null && beyond.isNotEmpty()) {
            log.info("past the edge of the penalties tried: {}", beyond)
            tried = more(tried, beyond)
            beyond = tried?.let { PenaltyChoice.beyond(heldOf(it), last?.penalty) }.orEmpty()
        }
        return tried
    }

    /** What every penalty [tried] held out. */
    private fun heldOf(tried: List<Tried>) = tried.associate { it.penalty to it.held }

    /**
     * Of the penalties [tried] on the [design], the state kept: the one chosen, the items scored by it in the last
     * walk.
     */
    private fun kept(design: Design, tried: List<Tried>): FittedBilinear {
        val kept = PenaltyChoice.kept(heldOf(tried), last?.penalty)
        val chosen = tried.first { it.penalty == kept }
        val fitted = FittedBilinear(design, rank, chosen.penalty, chosen.folds, beside(chosen, tried))
        val millis = System.currentTimeMillis() - started
        val scored = scored(fitted)
        log.info(
            "{} items × {} values, {} features of an item, {} of a value, {} names, {}: {} walks, {}; {}: {}; " +
                "chosen {} — in {} ms; of the values no item of the other folds has: {}",
            portions.items,
            values.valueCount,
            design.itemWidth,
            design.valueWidth,
            values.hints.size,
            if (last == null) "from scratch" else "from the last state",
            walks,
            where,
            timing,
            tried.joinToString("; ") { it.told() },
            chosen.penalty,
            System.currentTimeMillis() - started,
            tried.joinToString("; ") { it.unseenTold() },
        )
        return fitted.handedOver(reportOf(chosen, tried, millis), scored.heldOut(), scored.shares())
    }

    /**
     * Every penalty of [penalties], every fold of each, descended together over the portions by the [plan] on the
     * [design]: what each held out, its folds' weights; null when no item has a value of the facet. From the weights of
     * the penalty nearest it of those this fitting [tried] already, else from the last state's, else from the
     * [survey]'s start from scratch.
     */
    private fun descended(
        design: Design,
        survey: Survey?,
        penalties: List<Penalty>,
        plan: Plan,
        tried: List<Tried>,
    ): List<Tried>? {
        val count = penalties.size * folds
        val layout = ModelLayout(design, rank)
        // Every penalty from the weights of the nearest tried — of this fitting, else its own last weights carried to
        // this facet, those of the penalty nearest to it when it had none — or from a fresh start: from scratch, or
        // when the weights are all nought, where the two sides' products have no gradient and stay
        val used = survey?.used ?: BooleanArray(values.valueCount) { true }
        fun start(penalty: Penalty, k: Int): FloatArray {
            val near = tried.minByOrNull { it.penalty.distance(penalty) }
            val carried =
                if (near != null) layout.carried(near.folds[k], design)
                else last?.let { l -> layout.carried(l.nearest(penalty)[k], l.design) }
            return carried?.takeIf { theta -> theta.any { it != 0f } }
                ?: layout.start(k + 1L, used, survey?.common ?: 0f)
        }
        // Model q: the penalty q / folds, the fold q % folds
        val starts = List(count) { q -> start(penalties[q / folds], q % folds) }
        val models = Models(penalties, starts, layout)
        // Of no more items than a portion holds — of the survey's one portion, or the last state's — every model
        // searched over them whole; else the descent over the portions
        val alone = survey == null || survey.portions == 1
        if (alone && portions.items <= TaskPortions.MOST)
            searchedWhole(design, survey, models)?.let {
                return it.tried
            }
        val descent = Descent(portions, design, rank, models.penalties, models.ofFold, card, plan, survey == null, stop)
        descent.run(starts, models.heldOf, models.unseenOf)
        walks += plan.walks
        where = descent.where
        timing = descent.timing.told()
        return if (!descent.assigned) null else models.tried(descent.point)
    }

    /**
     * Every one of the [models] searched over the items whole ([WholeSearch]) on the [design]; null when they came in
     * more than one portion after all, their sums held out back to nought for the descent.
     */
    private fun searchedWhole(design: Design, survey: Survey?, models: Models): Searched? =
        try {
            val search =
                WholeSearch(portions, design, rank, models.penalties, models.ofFold, card, survey == null, stop)
            search.run(models.starts, models.heldOf, models.unseenOf)
            walks += 1
            where = search.where
            timing = search.timing.told()
            Searched(if (search.assigned) models.tried(search.point) else null)
        } catch (e: NotWhole) {
            log.info("{}: descended over the portions", e.message)
            walks += 1
            models.cleared()
            null
        }

    /** What a search of the items whole made: what every penalty held out, null when no item has a value. */
    private class Searched(val tried: List<Tried>?)

    /**
     * The models of a fitting of [tried] and [starts]: model q of the penalty q / folds and the fold q % folds, every
     * penalty's sums of what its folds held out of every pair ([held]) and of the values unseen ([unseen]).
     */
    private inner class Models(
        private val tried: List<Penalty>,
        val starts: List<FloatArray>,
        private val layout: ModelLayout,
    ) {
        private val f = this@PortionFitting.folds
        private val count = tried.size * f
        val penalties = Penalties.of(List(count) { tried[it / f] })
        val ofFold = IntArray(count) { it % f }
        private val held = List(tried.size) { Bilinear.Held() }
        private val unseen = List(tried.size) { Bilinear.Held() }
        val heldOf = List(count) { held[it / f] }
        val unseenOf = List(count) { unseen[it / f] }

        /** Every sum held out back to nought. */
        fun cleared() = (held + unseen).forEach { it.clear() }

        /** What every penalty held out and its folds' weights of the [point]. */
        fun tried(point: EnsemblePoint): List<Tried> = tried.mapIndexed { j, penalty ->
            Tried(penalty, held[j], unseen[j], List(f) { layout.weights(point.take(j * f + it)) })
        }
    }

    /**
     * THE LAST WALK: every item scored by the model [fitted] kept, as it will be scored — the pairs the user answered
     * on by the folds that held them out, the values' shares of the works.
     */
    private fun scored(fitted: FittedBilinear): ScoredPortions {
        val scored = ScoredPortions(fitted.scoringOf(values))
        portions.forEach { portion ->
            if (stop()) throw CancellationException("the fitting is given up")
            scored.add(portion)
        }
        return scored
    }

    /** What the fitting tried and chose, by their settings — the rank and the penalty — and held-out losses. */
    private fun reportOf(chosen: Tried, tried: List<Tried>, millis: Long): FitReport {
        fun settings(t: Tried) =
            mapOf(
                RANK_NAME to rank.toString(),
                SHARED to t.penalty.sharedLambda.toString(),
                OWN to t.penalty.ownLambda.toString(),
            )
        return FitReport(
            settings(chosen),
            chosen.held.mean,
            chosen.held.error,
            tried.map { FitTry(settings(it), it.held.mean, it.held.error, millis) },
            fromScratch = last == null,
        )
    }

    /** A penalty tried: what its folds held out, of every value and of those unseen, and the folds' weights. */
    private class Tried(
        val penalty: Penalty,
        val held: Bilinear.Held,
        private val unseen: Bilinear.Held,
        val folds: List<Weights>,
    ) {
        /** As the log tells it: the penalty and the held-out loss. */
        fun told() = "$penalty: %.4f ± %.4f".format(held.mean, held.error)

        /** As the log tells it: the held-out loss of the values no item of the other folds has. */
        fun unseenTold() =
            "$penalty: " + if (unseen.weight > 0) "%.4f ± %.4f".format(unseen.mean, unseen.error) else "none"
    }

    /**
     * Kept with the chosen weights: the folds' weights of the penalties a step beside the [chosen] one, each part apart
     * ([PenaltyChoice.beside]), each of the next refit's to go on from.
     */
    private fun beside(chosen: Tried, tried: List<Tried>): Map<Penalty, List<Weights>> {
        val beside = PenaltyChoice.beside(chosen.penalty).toSet()
        return tried.filter { it.penalty in beside }.associate { it.penalty to it.folds }
    }

    private companion object {
        /**
         * The names the settings are reported by ([FitReport]): the rank of the factorisation, the penalty on the
         * weights the values share, the one on every value's own ([Penalty]).
         */
        const val RANK_NAME = "r"
        const val SHARED = "λ"
        const val OWN = "λᵥ"
    }
}
