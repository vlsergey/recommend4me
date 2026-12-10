package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * THE SEARCHES OF THE MINIMA OF THE MODELS OF A ROUND BY LIMITED-MEMORY BFGS (Nocedal and Wright, "Numerical
 * Optimization", algorithms 7.4 and 7.5), MOVED IN STEP, A POINT AT A TIME: they name the points they want the function
 * at ([propose]) and are told what it is there ([answer]) — so that every model's point of a fitting is worked out in
 * one product of them all ([Ensemble]). The last [MEMORY] steps and changes of the gradient of a model stand for its
 * inverse Hessian ([Rings], [Direction]); each step is searched back from the full one until the function falls enough
 * (Armijo).
 *
 * THEY MOVE IN STEP SO THAT ONE OPERATION SERVES THEM ALL: every dot, axpy and scaling of a phase is one launch of a
 * kernel over every slot of the round ([SearchSpace], [Asked]) — the folds of a fitting are five, and what was five
 * launches of a slot each is one —, and the numbers the rule itself reads cross to the processor in one copy, twice a
 * step: the curvature of the step taken with the gradient's own dot, then the slope of the direction. Of a model of
 * half a million numbers a step of five searches was 485 launches and 15 waits for the card; it is 60 launches and two
 * of them (SearchMovesBench).
 *
 * The vectors lie where the fitting's [space] keeps them — on the card beside the point whose loss and gradient are
 * made there, else in the main memory —, and the point and the gradient of a slot of the ensemble are read and written
 * through them: this holds the rule of the searches alone, nothing of where their numbers are. In single precision, as
 * the models are — not the scorers' search of `libs/optim`, of doubles on the heap: of a model of 700 thousand numbers,
 * every fold's history of ten steps, half a gigabyte of the heap and every point copied between the two precisions a
 * step.
 *
 * A search ends when its value falls by less than a float can tell of the value itself, when its gradient is nought, or
 * after [maxSteps] steps — of the value itself, not of one, as the search of a whole problem ended before it was fitted
 * a portion at a time: of a loss of 0.005, as of most facets, that ended it at its sixth step, of author.today's tags
 * at λ = 0.1 a held-out loss of 0.0046 for 0.0035.
 */
internal class Searches(private val space: SearchSpace, private val maxSteps: Int) {
    private val slots = space.slots

    /** What every slot does in the operation at hand: filled anew for each, allocated once. */
    private val asked = Asked(slots)

    /** The remembered steps of every search: how many, and where its oldest is. */
    private val rings = Rings(slots)

    private val fx = FloatArray(slots)
    private val slope = FloatArray(slots)
    private val t = FloatArray(slots) { 1f }
    private val norm = FloatArray(slots)
    private val step = IntArray(slots)
    private val started = BooleanArray(slots)

    /** Whether a search has ended: its value no longer falls, its gradient is nought, or [maxSteps] were taken. */
    private val done = BooleanArray(slots) { true }

    /** Which searches take the step they proposed, which are at their first point, which want a direction. */
    private val takes = BooleanArray(slots)
    private val firsts = BooleanArray(slots)
    private val wants = BooleanArray(slots)

    /** Which slots the round has a model of: the rest take part in nothing. */
    private val every = BooleanArray(slots)

    /** Which searches are moving, and which ask for the numbers of an answer: told anew of every step. */
    private val moves = BooleanArray(slots)
    private val asks = BooleanArray(slots)

    private val direction = Direction(space, asked, rings, wants, norm)

    init {
        for (slot in 0 until slots) space.tell(slot, UNIT, 1f)
    }

    /** Whether every search has ended. */
    val allDone: Boolean
        get() = done.all { it }

    /**
     * THE SEARCHES BEGUN AT [starts], each of the order of the model's pieces ([Pieces]): a model a slot, and the slots
     * beyond them done before they begin. A search that begins remembers nothing — so the next penalty's searches of a
     * fitting are these again ([WholeSearch]), of the same vectors and the same numbers.
     */
    fun begin(starts: List<FloatArray>) {
        for (slot in 0 until slots) {
            every[slot] = slot < starts.size
            done[slot] = !every[slot]
            started[slot] = false
            rings.forgot(slot)
            fx[slot] = 0f
            slope[slot] = 0f
            t[slot] = 1f
            step[slot] = 0
        }
        starts.forEachIndexed { slot, start -> space.put(slot, X, start) }
    }

    /** The point every search wants the function at — the point reached once it is done — written as its slot's. */
    fun propose() {
        asked.told(moving()) { slot -> asked.of(slot, TRIAL, X) }
        space.adds(asked, 1f, keep = false)
        asked.told(moving()) { slot ->
            space.tell(slot, STEP, t[slot])
            asked.of(slot, TRIAL, D, times = STEP)
        }
        space.adds(asked, 1f, keep = true)
        asked.told(every) { slot -> asked.of(slot, if (moves[slot]) TRIAL else X) }
        space.movesPieces(asked, gradient = false, out = true)
    }

    /** The function at the points proposed: [losses], the gradients where the ensemble's step left the slots'. */
    fun answer(losses: FloatArray) {
        told(losses)
        if (asking().none { it }) return
        filled()
        settled(losses, space.numbers())
        direction.made(slope)
    }

    /** Which searches are moving: begun, and not done — the rest propose the points they stand at. */
    private fun moving(): BooleanArray {
        for (slot in 0 until slots) moves[slot] = started[slot] && !done[slot]
        return moves
    }

    /** What every search makes of the loss it is told: the step taken, searched back, or its first point. */
    private fun told(losses: FloatArray) {
        for (slot in 0 until slots) {
            takes[slot] = false
            firsts[slot] = false
            wants[slot] = false
            val loss = losses[slot]
            when {
                done[slot] -> {}
                !started[slot] -> {
                    started[slot] = true
                    fx[slot] = loss
                    firsts[slot] = true
                }
                // A step too short to move the point by what a float can tell is the last one tried; a value no float
                // holds is no fall, and of the shortest step it ends the search where it is
                loss > fx[slot] + SUFFICIENT * t[slot] * slope[slot] || !loss.isFinite() ->
                    if (t[slot] >= RESOLUTION && loss.isFinite()) t[slot] *= BACKTRACK else done[slot] = true
                else -> takes[slot] = true
            }
        }
    }

    /**
     * The step taken and the change of the gradient written into the ring of every search that takes one, its curvature
     * asked for, and the point and the gradient of every one of them read anew — with the gradient's own dot, by which
     * the rule tells a gradient of nought.
     */
    private fun filled() {
        asked.told(takes) { slot -> asked.of(slot, STEPS + rings.next(slot)) }
        space.movesPieces(asked, gradient = false, out = false)
        asked.told(takes) { slot -> asked.of(slot, STEPS + rings.next(slot), X) }
        space.adds(asked, -1f, keep = true)
        asked.told(takes) { slot -> asked.of(slot, CHANGES + rings.next(slot)) }
        space.movesPieces(asked, gradient = true, out = false)
        asked.told(takes) { slot -> asked.of(slot, CHANGES + rings.next(slot), G) }
        space.adds(asked, -1f, keep = true)
        asked.told(takes) { slot ->
            asked.of(slot, STEPS + rings.next(slot), CHANGES + rings.next(slot), into = SY)
        }
        space.dots(asked)
        asked.told(takes) { slot -> asked.of(slot, X) }
        space.movesPieces(asked, gradient = false, out = false)
        asked.told(asking()) { slot -> asked.of(slot, G) }
        space.movesPieces(asked, gradient = true, out = false)
        asked.told(asking()) { slot -> asked.of(slot, G, G, into = GG) }
        space.dots(asked)
    }

    /** Which searches ask for the numbers of this answer: those taking a step, and those at their first point. */
    private fun asking(): BooleanArray {
        for (slot in 0 until slots) asks[slot] = takes[slot] || firsts[slot]
        return asks
    }

    /**
     * What the rule makes of the two numbers brought to the processor: a step of positive curvature alone is
     * remembered, and a search whose value no longer falls, whose gradient is nought or which has taken its last step
     * ends.
     */
    private fun settled(losses: FloatArray, numbers: FloatArray) {
        for (slot in 0 until slots) {
            if (!takes[slot] && !firsts[slot]) continue
            norm[slot] = sqrt(numbers[slot * SCALARS + GG])
            val nought = norm[slot] == 0f || !norm[slot].isFinite()
            if (firsts[slot]) done[slot] = !losses[slot].isFinite() || nought
            else stepped(slot, losses, numbers, nought)
            wants[slot] = !done[slot]
            if (wants[slot]) t[slot] = 1f
        }
    }

    /** The step of the [slot] taken: remembered where its curvature is positive, and the fall of the value weighed. */
    private fun stepped(slot: Int, losses: FloatArray, numbers: FloatArray, nought: Boolean) {
        val curvature = numbers[slot * SCALARS + SY]
        if (curvature > 0f) {
            space.tell(slot, RHO + rings.next(slot), 1f / curvature)
            rings.grew(slot)
        }
        val fell = fx[slot] - losses[slot]
        fx[slot] = losses[slot]
        step[slot]++
        done[slot] = (step[slot] > 1 && abs(fell) <= RESOLUTION * abs(fx[slot])) || step[slot] >= maxSteps || nought
    }

    companion object {
        /** The steps remembered: Nocedal and Wright advise 3 to 20; the middle of it. */
        const val MEMORY = 10

        /** The point reached, its gradient, the direction, the point proposed, and the two rings of the steps. */
        const val X = 0
        const val G = 1
        const val D = 2
        const val TRIAL = 3
        const val STEPS = 4
        const val CHANGES = STEPS + MEMORY

        /** The vectors of one search. */
        const val VECTORS = CHANGES + MEMORY

        /** The ρ of every remembered step, and the α of every step of the first loop. */
        const val RHO = 0
        const val ALPHA = RHO + MEMORY

        /** The numbers of a step: β and γ of the recursion, the curvature, the gradient's dot, the slope. */
        const val BETA = ALPHA + MEMORY
        const val GAMMA = BETA + 1
        const val SY = GAMMA + 1
        const val GG = SY + 1
        const val SLOPE = GG + 1

        /** The length of the step tried, what the processor scales by, and one. */
        const val STEP = SLOPE + 1
        const val SCALE = STEP + 1
        const val UNIT = SCALE + 1

        /** The numbers of one search. */
        const val SCALARS = UNIT + 1

        /** The sufficient fall of the Armijo condition, c₁ of Nocedal and Wright (3.4). */
        private const val SUFFICIENT = 1e-4f

        /** The least relative difference of two floats: a fall below it of the value is no fall a float can tell. */
        private val RESOLUTION = Math.ulp(1f)

        /** Backtracking by halves: ρ = ½ of Nocedal and Wright, algorithm 3.1. */
        private const val BACKTRACK = 0.5f
    }
}
