package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.Matrix
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(Descent::class.java)

/**
 * THE DESCENT OF EVERY MODEL OF A FITTING OVER THE PORTIONS OF THE ITEMS ([TaskPortions]): a portion at a time, its
 * items' every model's loss and gradient in one product ([Ensemble]) and the points moved by it ([Adam]) — a few steps
 * a portion, as many walks over them all as the [plan] says. Nothing of a portion outlives its turn: what the descent
 * keeps is the points of the models ([point]), their running means, and a few numbers of every value.
 *
 * Of [penalties] and [folds], a model each: its penalties and the fold it is held out of. EVERY ITEM IS JUDGED BY A
 * MODEL THAT DID NOT LEARN FROM IT: on the last walk, every portion's items of a fold are scored by that fold's model
 * before its steps on the portion ([held], [unseen]) — the model never stepped on them, in this walk or before.
 *
 * THE NAMES OF THE VALUES AS TEXTS ([SuggestionTask.hints]) learnt from with the items, a share of them a portion — as
 * many as the portion's share of the items: a step's loss is a mean over the pairs it reads, and the names weigh in it
 * as they weigh in the whole.
 */
internal class Descent(
    private val portions: TaskPortions,
    private val design: Design,
    private val rank: Int,
    private val penalties: Penalties,
    private val folds: IntArray,
    private val card: Cublas?,
    private val plan: Plan,
    /**
     * Whether the [design] is the last state's, carried to the facet without a walk over the items: a portion of a
     * block it does not know then ends the descent ([UnknownBlock]).
     */
    private val layoutCarried: Boolean = false,
    private val stop: () -> Boolean,
) {
    private val values = portions.values
    private val m = values.valueCount
    private val count = penalties.size

    /** The features of every value, made once for every portion. */
    private val z: Matrix = design.values(values)

    /** The point of every model and its gradient, kept over the portions. */
    val point = EnsemblePoint(count, rank, design.itemWidth, design.valueWidth, m)

    /**
     * The weights of the items' features of every model on the card for the whole descent, with their slopes and the
     * running means of their moves ([WeightsOnCard]): the one piece of a point that is large, which every step sent
     * there and took back, and whose move the processor made over its own memory. Null when there is no card or no room
     * on it: the descent goes on as it did.
     */
    private val weights = WeightsOnCard.of(card, count, rank.toLong() * design.itemWidth)
    private val adam = Adam(point, weights)

    /** Where the time of the steps went. */
    val timing = FitTiming()

    /** Of every fold, the values an item outside it has: marked as the walks pass the items. */
    private val seen = Array(BilinearSuggester.FOLDS) { BooleanArray(m) }

    /** Whether any item fitted on has a value of the facet. */
    var assigned = false
        private set

    /** Where the last portion's products were made, as the log tells it. */
    var where = ""
        private set

    /**
     * The walks of the [plan] from the [starts] (of [Bilinear]'s layout, a model each), every model's held-out loss on
     * the last walk added to its sums of [held] — of every pair — and of [unseen] — of the values no item outside its
     * fold has: a sum each, the folds of a penalty sharing one.
     */
    fun run(starts: List<FloatArray>, held: List<Bilinear.Held>, unseen: List<Bilinear.Held>) {
        starts.forEachIndexed { model, theta -> point.put(model, theta) }
        weights?.send(point.aT)
        try {
            walked(held, unseen)
        } finally {
            // The weights are read of the point by what the fitting does with it: brought back however this ended,
            // and the card's rooms of the descent given back
            weights?.bring(point.aT)
            weights?.close()
        }
    }

    /** The walks of the plan, the weights of the models where [run] put them. */
    private fun walked(held: List<Bilinear.Held>, unseen: List<Bilinear.Held>) {
        val losses = FloatArray(count)
        var step = 0
        // The steps of every walk, a portion of the works a step's turn: of a facet of many works, minutes
        val progress = LoggedProgress(log, "the steps of the descent of $count models", plan.steps.toLong())
        for (walk in 0 until plan.walks) {
            val last = walk == plan.walks - 1
            var offset = 0L
            var owed = 0.0
            portions.forEach { portion ->
                if (stop()) throw CancellationException("the fitting is given up")
                val n = portion.itemCount
                if (n == 0) return@forEach
                if (layoutCarried && walk == 0) knowsBlocks(portion)
                // The steps of the walk shared among its portions by their items, every portion one at least
                owed += plan.stepsPerWalk.toDouble() * n / portions.items
                val steps = maxOf(1, owed.roundToInt())
                owed -= steps
                assigned = assigned || portion.assigned.any { it.isNotEmpty() }
                val made = System.nanoTime()
                val problem = Problem(withHints(portions, portion, offset), design, BilinearSuggester.FOLDS, z)
                problem.markSeen(seen)
                Ensemble(problem, rank, penalties, folds, card, point, timing, weights).use { ensemble ->
                    timing.making += System.nanoTime() - made
                    timing.portions++
                    if (last) ensemble.heldOut(held, unseen, ::unseenOutside)
                    repeat(steps) {
                        if (stop()) throw CancellationException("the fitting is given up")
                        ensemble.step(losses)
                        val started = System.nanoTime()
                        adam.step(losses, plan.rate(step++))
                        timing.moves += System.nanoTime() - started
                        timing.rounds++
                        progress.advance()
                    }
                    where = placeOf(ensemble)
                }
                offset += n
            }
        }
        progress.endedIfLong()
    }

    /** The [portion]'s blocks known to the layout carried: else the descent ends ([UnknownBlock]). */
    private fun knowsBlocks(portion: SuggestionTask) {
        val unknown = design.unknownBlocks(portion)
        if (unknown.isNotEmpty()) throw UnknownBlock(unknown)
    }

    /** The values no item outside the [fold] has, of the items the walks passed. */
    private fun unseenOutside(fold: Int): BooleanArray = BooleanArray(m) { !seen[fold][it] }

    companion object {
        /**
         * The [portion] of the [portions], its items from the [offset]th of the walk, with its share of the names of
         * the values: those whose place among them is the place of its items among every item.
         */
        fun withHints(portions: TaskPortions, portion: SuggestionTask, offset: Long): SuggestionTask {
            val values = portions.values
            val h = values.hints.size
            val to = ((offset + portion.itemCount) * h / portions.items).toInt().coerceAtMost(h)
            val from = (offset * h / portions.items).toInt().coerceAtMost(to)
            val texts = if (to > from) values.hintTexts.gather(IntArray(to - from) { from + it }) else Matrix(0, 0)
            return SuggestionTask(
                portion.itemIds,
                portion.inputs,
                portion.values,
                portion.valueKeys,
                portion.assigned,
                portion.confirmed,
                portion.rejected,
                portion.context,
                portion.contextKeys,
                portion.allowed,
                portion.groupings,
                portion.lackWeight,
                portion.examples,
                values.hints.subList(from, to),
                texts,
                portion.drafts,
                portion.draftWeight,
                portion.barred,
                portion.foldKeys,
            )
        }

        private const val ON_CARD = "the items' features on the card (cuBLAS)"
        private const val ON_PROCESSOR = "on the processor (OpenBLAS)"

        /** Where the [ensemble] made its products, as the log tells it. */
        fun placeOf(ensemble: Ensemble): String {
            val features = if (ensemble.featuresOnCard) ON_CARD else ON_PROCESSOR
            return features + if (ensemble.pairsOnCardUsed) ", the pairs and names on the card" else ""
        }

        /** [placeOf] with where the vectors of the searches of the minima lie ([SearchSpace]). */
        fun placeOfSearch(ensemble: Ensemble): String {
            val vectors = if (ensemble.searchSpace.onCard) "on the card" else "in the main memory"
            return placeOf(ensemble) + ", the searches' vectors $vectors"
        }
    }
}

/**
 * A portion's items have an input block the layout carried from the last state does not know ([Descent]): its scale is
 * of the items, seen in a walk of their own.
 */
internal class UnknownBlock(names: List<String>) : IllegalStateException("blocks the last layout does not know: $names")

/**
 * HOW FAR A DESCENT GOES ([Descent]): how many [walks] over the portions, how many steps a walk — shared among the
 * portions by their items —, and the rate of every step: from its [rate] at the start down to a hundredth of it at the
 * end along half a cosine — the far moves first, the noise of the portions against the whole quieted at the end.
 */
internal class Plan(val walks: Int, val stepsPerWalk: Int, private val rate: Float) {
    /** The steps of the descent in all. */
    val steps = walks * stepsPerWalk

    /** The rate of the step [step]. */
    fun rate(step: Int): Float {
        val done = (step.toDouble() / steps).coerceIn(0.0, 1.0)
        return (rate * (FLOOR + (1 - FLOOR) * (1 + cos(PI * done)) / 2)).toFloat()
    }

    companion object {
        /** The least share of the first rate the last step is taken at. */
        private const val FLOOR = 0.01

        /**
         * The steps a descent from scratch takes in all, at least: a portion of every item takes them as a whole's
         * descent; the more portions, the more steps — a step a portion of every walk.
         */
        private const val STEPS = 600

        /**
         * THE STEPS BY THE ITEMS: a step's time is as its items', and the steps of a facet of fewer items than a
         * portion's — its every step of every item, the whole's own gradient — as many as the time of [STEPS] of a
         * whole portion holds, [MOST_STEPS] at most. Six hundred steps leave the few items' optimum unreached — the
         * site's 67 works of the tests' tags: the loss of a fold 1% above the optimum of a search of it whole (L-BFGS),
         * the chance of a work of none of its examples a tenth or two off; three times as many come down to it, the
         * chances within their third digit, the gradient flatter than the search's at its end.
         */
        private const val ITEM_STEPS = STEPS.toLong() * TaskPortions.MOST
        private const val MOST_STEPS = 3 * STEPS

        /**
         * The walks of a descent from scratch: a source of many portions — every walk reading every work of it anew —
         * walks them fewer times, each a step of each portion; of a few, as many as its steps ask, [MOST_WALKS] at
         * most, the steps of a walk shared among them.
         */
        private const val LEAST_WALKS = 3
        private const val MOST_WALKS = 6

        /** The first rate from scratch: a weight moves by about as much a step. */
        private const val RATE = 0.03f

        /**
         * Gone on from the state fitted last: two walks — the held-out losses are of the second, the values each fold
         * has not seen known of the first — of a third of the steps, at a third of the rate: a few works or answers
         * more move the optimum a little.
         */
        private const val ON_WALKS = 2
        private const val ON_SHARE = 3
        private const val ON_RATE = RATE / ON_SHARE

        /** The steps from scratch of a facet of [items] items ([ITEM_STEPS]). */
        private fun stepsOf(items: Int): Int =
            (ITEM_STEPS / maxOf(1, items)).coerceIn(STEPS.toLong(), MOST_STEPS.toLong()).toInt()

        /** The plan from scratch of a facet of [items] items in [portions] portions. */
        fun fromScratch(portions: Int, items: Int): Plan {
            val steps = stepsOf(items)
            val walks = ((steps + portions - 1) / maxOf(1, portions)).coerceIn(LEAST_WALKS, MOST_WALKS)
            return Plan(walks, maxOf(portions, (steps + walks - 1) / walks), RATE)
        }

        /** The plan gone on from the state fitted last, of a facet of [items] items in [portions] portions. */
        fun goneOn(portions: Int, items: Int): Plan =
            Plan(ON_WALKS, maxOf(portions, stepsOf(items) / ON_SHARE / ON_WALKS), ON_RATE)
    }
}
