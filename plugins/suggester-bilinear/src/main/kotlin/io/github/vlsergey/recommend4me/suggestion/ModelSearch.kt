package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * ONE MODEL'S SEARCH FOR ITS MINIMUM BY LIMITED-MEMORY BFGS (Nocedal and Wright, "Numerical Optimization", algorithms
 * 7.4 and 7.5), A POINT AT A TIME: it names the point it wants the function at ([propose]) and is told what the
 * function is there ([answer]) — so that every model's point of a fitting is worked out in one product of them all
 * ([Ensemble]). The last [MEMORY] steps and changes of the gradient stand for the inverse Hessian; each step is
 * searched back from the full one until the function falls enough (Armijo). In single precision, as the model is — not
 * the scorers' search of `libs/optim`, of doubles on the heap: of a model of 700 thousand numbers, every fold's history
 * of ten steps, half a gigabyte of the heap and every point copied between the two precisions a step.
 *
 * The vectors of the search lie where the fitting's [space] keeps them — on the card beside the point whose loss and
 * gradient are made there, else in the main memory ([SearchSpace]) —, and the point and the gradient of its [slot] of
 * the ensemble are read and written through them: this holds the rule of the search alone, nothing of where its numbers
 * are.
 *
 * It ends when the value falls by less than a float can tell of the value itself, when the gradient is nought, or after
 * [maxSteps] steps — of the value itself, not of one, as the search of a whole problem ended before it was fitted a
 * portion at a time: of a loss of 0.005, as of most facets, that ended it at its sixth step, of author.today's tags at
 * λ = 0.1 a held-out loss of 0.0046 for 0.0035.
 */
internal class ModelSearch<V : SearchVector<V, S>, S : SearchScalar>(
    private val space: SearchSpace<V, S>,
    private val slot: Int,
    private val maxSteps: Int,
) {
    /** The point reached: the minimum once [done]. */
    private val x = space.vector()
    private val g = space.vector()
    private val d = space.vector()
    private val trial = space.vector()
    private val steps = List(MEMORY) { space.vector() }
    private val changes = List(MEMORY) { space.vector() }

    /**
     * The numbers of the recursion, where the vectors are ([SearchScalar]): the ρ of every remembered step, the α of
     * every one of the first loop, and the two a step of the second loop and the γ are made of. Read by the dots and
     * the axpys there, by the processor never.
     */
    private val rhos = List(MEMORY) { space.scalar() }
    private val alphas = List(MEMORY) { space.scalar() }
    private val beta = space.scalar()
    private val gamma = space.scalar()

    /** How many steps are remembered, and where the oldest of them is in the ring. */
    private var remembered = 0
    private var oldest = 0
    private var fx = 0f
    private var slope = 0f
    private var t = 1f
    private var step = 0
    private var started = false

    /** Whether the search has ended: the value no longer falls, the gradient is nought, or [maxSteps] were taken. */
    var done = false
        private set

    /** The search begun at [start], of the order of the model's pieces ([Pieces]). */
    fun begin(start: FloatArray) = x.put(start)

    /** The point the search wants the function at — the point reached once it is [done] — written as its slot's. */
    fun propose() {
        if (!started || done) {
            x.writePoint(slot)
            return
        }
        trial.copyFrom(x)
        trial.add(t, d)
        trial.writePoint(slot)
    }

    /** The function at the point proposed: [loss], its gradient where the ensemble's step left the slot's. */
    fun answer(loss: Float) {
        when {
            done -> {}
            !started -> first(loss)
            // A step too short to move the point by what a float can tell is the last one tried; a value no float
            // holds is no fall, and of the shortest step it ends the search where it is
            loss > fx + SUFFICIENT * t * slope || !loss.isFinite() ->
                if (t >= RESOLUTION && loss.isFinite()) t *= BACKTRACK else done = true
            else -> taken(loss)
        }
    }

    /** The function at the start: [loss], its gradient the slot's. */
    private fun first(loss: Float) {
        started = true
        fx = loss
        g.readGradient(slot)
        if (!loss.isFinite() || !direction()) done = true
    }

    /** The step to the point proposed taken, the function there [loss], its gradient the slot's. */
    private fun taken(loss: Float) {
        // The step taken and the change of the gradient, into the ring's next place: only a step of positive curvature
        // stands for the Hessian
        val at = (oldest + remembered) % MEMORY
        val s = steps[at]
        val y = changes[at]
        s.readPoint(slot)
        s.add(-1f, x)
        y.readGradient(slot)
        y.add(-1f, g)
        val sy = s.dot(y)
        if (sy > 0f) {
            rhos[at].set(1f / sy)
            if (remembered < MEMORY) remembered++ else oldest = (oldest + 1) % MEMORY
        }
        x.readPoint(slot)
        g.readGradient(slot)
        val fell = fx - loss
        fx = loss
        step++
        done = (step > 1 && abs(fell) <= RESOLUTION * abs(fx)) || step >= maxSteps || !direction()
    }

    /**
     * The next direction: minus the gradient times the inverse Hessian the remembered steps stand for (two loops,
     * algorithm 7.4), the step back to one; false when the gradient is nought.
     */
    private fun direction(): Boolean {
        val gNorm = sqrt(g.dot(g))
        if (gNorm == 0f || !gNorm.isFinite()) return false
        d.copyFrom(g)
        for (r in remembered - 1 downTo 0) {
            val k = (oldest + r) % MEMORY
            steps[k].dotInto(d, times = rhos[k], into = alphas[r])
            d.addTimes(alphas[r], null, -1f, changes[k])
        }
        if (remembered == 0) {
            d.scale(1f / gNorm)
        } else {
            val k = (oldest + remembered - 1) % MEMORY
            steps[k].dotInto(changes[k], times = null, into = gamma)
            changes[k].dotInto(changes[k], times = null, into = beta)
            d.scaleByRatio(gamma, beta)
        }
        for (r in 0 until remembered) {
            val k = (oldest + r) % MEMORY
            changes[k].dotInto(d, times = rhos[k], into = beta)
            d.addTimes(alphas[r], beta, 1f, steps[k])
        }
        d.scale(-1f)
        slope = g.dot(d)
        if (slope >= 0) {
            // Not a descent: the history is forgotten, the gradient followed
            remembered = 0
            oldest = 0
            d.copyFrom(g)
            d.scale(-1f / gNorm)
            slope = g.dot(d)
        }
        t = 1f
        return true
    }

    companion object {
        /** The steps remembered: Nocedal and Wright advise 3 to 20; the middle of it. */
        const val MEMORY = 10

        /** The vectors of one search: the point, the gradient, the direction, the trial, and the steps remembered. */
        const val VECTORS = 4 + 2 * MEMORY

        /** The numbers of one search: a ρ and an α of every remembered step, and the two of the second loop and γ. */
        const val SCALARS = 2 * MEMORY + 2

        /** The sufficient fall of the Armijo condition, c₁ of Nocedal and Wright (3.4). */
        private const val SUFFICIENT = 1e-4f

        /** The least relative difference of two floats: a fall below it of the value is no fall a float can tell. */
        private val RESOLUTION = Math.ulp(1f)

        /** Backtracking by halves: ρ = ½ of Nocedal and Wright, algorithm 3.1. */
        private const val BACKTRACK = 0.5f
    }
}
