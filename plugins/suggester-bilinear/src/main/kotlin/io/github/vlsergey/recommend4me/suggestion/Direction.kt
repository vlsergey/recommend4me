package io.github.vlsergey.recommend4me.suggestion

/**
 * THE DIRECTION OF EVERY SEARCH OF A ROUND THAT WANTS ONE ([Searches]): minus its gradient times the inverse Hessian
 * its remembered steps stand for — the two loops of Nocedal and Wright's algorithm 7.4, over the ring of every slot
 * ([Rings]) —, and the slope of what came out, by which the rule tells a direction that descends from one that does
 * not.
 *
 * THE LOOPS THEMSELVES CANNOT BE TAKEN TOGETHER: the α of a step is of the direction the step before it changed. What
 * is taken together is the slots: every dot, axpy and scaling of a phase is one operation of every slot of the round at
 * once ([SearchSpace], [Asked]), and the numbers it leaves stay where the vectors are — only the slope crosses to the
 * processor, with every slot's in one copy.
 */
internal class Direction(
    private val space: SearchSpace,
    private val asked: Asked,
    private val rings: Rings,
    /** Which searches want a direction, the length of whose gradient is [norm]: filled by the rule before each. */
    private val wants: BooleanArray,
    private val norm: FloatArray,
) {
    /** Which searches' directions do not descend: of a step where none do, nothing more is done. */
    private val uphill = BooleanArray(wants.size)

    /** The direction of every search that wants one, and the slope of it: of every slot, where there is none, 0. */
    fun made(slope: FloatArray) {
        if (wants.none { it }) return
        asked.told(wants) { slot -> asked.of(slot, Searches.D, Searches.G) }
        space.adds(asked, 1f, keep = false)
        for (r in Searches.MEMORY - 1 downTo 0) backward(r)
        scaled()
        for (r in 0 until Searches.MEMORY) forward(r)
        asked.told(wants) { slot -> asked.of(slot, Searches.D, Searches.D) }
        space.adds(asked, -1f, keep = false)
        sloped(slope)
    }

    /** The [r]th step of the first loop: α = ρ (s · d), then d -= α y. */
    private fun backward(r: Int) {
        if (!remembers(r)) return
        asked.told(wants) { slot ->
            if (r < rings.count(slot)) {
                val k = rings.at(slot, r)
                asked.of(slot, Searches.STEPS + k, Searches.D, Searches.RHO + k, Searches.ALPHA + r)
            }
        }
        space.dots(asked)
        asked.told(wants) { slot ->
            if (r < rings.count(slot)) {
                asked.of(slot, Searches.D, Searches.CHANGES + rings.at(slot, r), Searches.ALPHA + r)
            }
        }
        space.adds(asked, -1f, keep = true)
    }

    /** The [r]th step of the second loop: β = ρ (y · d), then d += (α − β) s. */
    private fun forward(r: Int) {
        if (!remembers(r)) return
        asked.told(wants) { slot ->
            if (r < rings.count(slot)) {
                val k = rings.at(slot, r)
                asked.of(slot, Searches.CHANGES + k, Searches.D, Searches.RHO + k, Searches.BETA)
            }
        }
        space.dots(asked)
        asked.told(wants) { slot ->
            if (r < rings.count(slot)) {
                asked.of(slot, Searches.D, Searches.STEPS + rings.at(slot, r), Searches.ALPHA + r, Searches.BETA)
            }
        }
        space.adds(asked, 1f, keep = true)
    }

    /**
     * The direction scaled between the loops: by the curvature of the last remembered step (γ of algorithm 7.4), or, of
     * a search that remembers none, to a step of the length of one — its gradient's own.
     */
    private fun scaled() {
        asked.told(wants) { slot ->
            if (rings.count(slot) > 0) {
                val k = rings.last(slot)
                asked.of(slot, Searches.STEPS + k, Searches.CHANGES + k, into = Searches.GAMMA)
            }
        }
        space.dots(asked)
        asked.told(wants) { slot ->
            if (rings.count(slot) > 0) {
                val k = rings.last(slot)
                asked.of(slot, Searches.CHANGES + k, Searches.CHANGES + k, into = Searches.BETA)
            }
        }
        space.dots(asked)
        asked.told(wants) { slot ->
            if (rings.count(slot) > 0) asked.of(slot, Searches.D, times = Searches.GAMMA, into = Searches.BETA)
        }
        space.scalesByRatio(asked)
        asked.told(wants) { slot -> if (rings.count(slot) == 0) toNorm(slot, 1f) }
        space.scalesByRatio(asked)
    }

    /**
     * The slope of the direction, brought to the processor with every slot's in one copy: a direction that does not
     * descend — of a history the curvature of the losses outgrew — is given up, the history forgotten and the gradient
     * followed instead.
     */
    private fun sloped(slope: FloatArray) {
        asked.told(wants) { slot -> asked.of(slot, Searches.G, Searches.D, into = Searches.SLOPE) }
        space.dots(asked)
        val told = space.numbers()
        uphill.fill(false)
        for (slot in wants.indices) {
            if (!wants[slot]) continue
            slope[slot] = told[slot * Searches.SCALARS + Searches.SLOPE]
            uphill[slot] = slope[slot] >= 0f
            if (uphill[slot]) rings.forgot(slot)
        }
        if (uphill.none { it }) return
        asked.told(uphill) { slot -> asked.of(slot, Searches.D, Searches.G) }
        space.adds(asked, 1f, keep = false)
        asked.told(uphill) { slot -> toNorm(slot, -1f) }
        space.scalesByRatio(asked)
        asked.told(uphill) { slot -> asked.of(slot, Searches.G, Searches.D, into = Searches.SLOPE) }
        space.dots(asked)
        val again = space.numbers()
        for (slot in wants.indices) {
            if (uphill[slot]) slope[slot] = again[slot * Searches.SCALARS + Searches.SLOPE]
        }
    }

    /** The direction of the [slot] to be scaled by [sign] over the length of its gradient. */
    private fun toNorm(slot: Int, sign: Float) {
        space.tell(slot, Searches.SCALE, sign / norm[slot])
        asked.of(slot, Searches.D, times = Searches.SCALE, into = Searches.UNIT)
    }

    /** Whether any search wanting a direction remembers an [r]th step. */
    private fun remembers(r: Int) = wants.indices.any { wants[it] && r < rings.count(it) }
}
