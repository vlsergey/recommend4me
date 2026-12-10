package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.Simd

/**
 * WHAT EVERY SLOT OF A ROUND DOES IN ONE OPERATION OF THE SEARCHES ([SearchSpace]): which of its vectors the two sides
 * are, which of its numbers the multiplier and the place of the sum, and whether it takes part at all — a slot whose
 * search is done, or which has fewer remembered steps than the step of the recursion asks for, takes none.
 *
 * One of these an operation of a step, filled anew for every one of them: the searches of a round move in step, so what
 * would be a launch of a slot each is one launch of them all, and nothing is allocated a step.
 */
internal class Asked(private val slots: Int) {
    private val parts = IntArray(slots)

    /** No slot takes part, till one is told to. */
    fun none() = parts.fill(0)

    /**
     * The [slot] takes part: of its vectors [a] and [b], of its numbers [times] — the multiplier, or [NONE] — and
     * [into] — where the sum goes, or what is taken away from the multiplier, or [NONE].
     */
    fun of(slot: Int, a: Int, b: Int = 0, times: Int = NONE, into: Int = NONE) {
        parts[slot] = a or (b shl SIDE_B) or ((times + 1) shl TIMES) or ((into + 1) shl INTO) or (1 shl TAKES_PART)
    }

    /**
     * Filled anew: what every slot of [which] does in the operation at hand, told by [body] — nothing of the rest, and
     * nothing allocated.
     */
    inline fun told(which: BooleanArray, body: (Int) -> Unit) {
        none()
        which.forEachIndexed { slot, takes -> if (takes) body(slot) }
    }

    /** What the [slot] does, as the kernels of the card read it (`search.cu`). */
    fun part(slot: Int) = parts[slot]

    /** Whether the [slot] takes part. */
    fun takesPart(slot: Int) = (parts[slot] shr TAKES_PART) and 1 == 1

    /** The vector of the first side of the [slot]. */
    fun a(slot: Int) = parts[slot] and FIVE_BITS

    /** The vector of the other side of the [slot]. */
    fun b(slot: Int) = (parts[slot] shr SIDE_B) and FIVE_BITS

    /** The number of the multiplier of the [slot], or [NONE]. */
    fun times(slot: Int) = ((parts[slot] shr TIMES) and SIX_BITS) - 1

    /** The number of the sum of the [slot], or of what is taken away, or [NONE]. */
    fun into(slot: Int) = ((parts[slot] shr INTO) and SIX_BITS) - 1

    /** Whether any slot takes part: an operation of none is not launched at all. */
    val any: Boolean
        get() = parts.any { (it shr TAKES_PART) and 1 == 1 }

    companion object {
        /** A number of nowhere: no multiplier of a dot, nothing taken away from an axpy's own. */
        const val NONE = -1

        private const val FIVE_BITS = 31
        private const val SIX_BITS = 63
        private const val SIDE_B = 5
        private const val TIMES = 10
        private const val INTO = 16
        private const val TAKES_PART = 22
    }
}

/**
 * WHERE THE VECTORS AND THE NUMBERS OF THE SEARCHES OF ONE FITTING LIE: in the main memory ([SearchInMemory]) or in the
 * card's own ([SearchOnCard]) — of every slot of the round [Searches.VECTORS] vectors of [size] numbers and
 * [Searches.SCALARS] numbers, each named by its place among them ([Searches]). Every operation is of every slot at once
 * ([Asked]): on the card one launch of a kernel does them all, and the numbers of them all are brought to the processor
 * by one copy ([numbers]) — twice a step of the searches, where their rule decides ([Searches]).
 *
 * On the card the point does not cross the bus while the searches run — the ensemble's step finds it there and leaves
 * its gradient there — and is brought to the main memory once a search is done ([bring]); in the main memory the point
 * and the gradient are the ensemble's own pieces ([EnsemblePoint]) and there is nothing to bring. Freed by [close].
 */
internal interface SearchSpace : AutoCloseable {
    /** The numbers of one model. */
    val size: Int

    /** The slots of the round: a search each. */
    val slots: Int

    /** Whether the point and the gradient are on the card: the ensemble's step neither sends nor brings them. */
    val onCard: Boolean

    /** Of every slot of [asked]: `Σ a·b`, times its multiplier where it has one, into its number. */
    fun dots(asked: Asked)

    /**
     * Of every slot of [asked]: `a = (keep ? a : 0) + c · b`, times its own `times − into` where it has them — the
     * multipliers of the axpys of the recursion, which the dots left where the vectors are.
     */
    fun adds(asked: Asked, c: Float, keep: Boolean)

    /** Of every slot of [asked]: `a *= times / into`, the numbers read where they are. */
    fun scalesByRatio(asked: Asked)

    /**
     * Of every slot of [asked]: its vector `a` read from the point of that slot of the ensemble — or from its
     * [gradient] — or, [out], written as that point, where the ensemble's step reads it.
     */
    fun movesPieces(asked: Asked, gradient: Boolean, out: Boolean)

    /**
     * The numbers of every slot, brought to the processor as they are: the one place where it waits for the card. The
     * array is the space's own and holds till it is asked again.
     */
    fun numbers(): FloatArray

    /** The number [which] of the [slot] told by the processor. */
    fun tell(slot: Int, which: Int, value: Float)

    /** The numbers [from] written as the vector [which] of the [slot], in the order of the pieces. */
    fun put(slot: Int, which: Int, from: FloatArray)

    /** The point of the [slot] brought to the main memory, where the fitting reads it once the search is done. */
    fun bring(slot: Int)

    /** [body] while nothing else works on the card; of the main memory's vectors, [body] itself. */
    fun <T> holding(body: () -> T): T
}

/**
 * THE VECTORS OF THE SEARCHES IN THE MAIN MEMORY, beside the ensemble's point there ([EnsemblePoint]): every vector of
 * every slot in one array off the heap, as on the card, the operations SIMD's ([Simd]) over every slot that takes part;
 * the point and the gradient of a slot are the pieces of the ensemble's own, so [bring] does nothing.
 */
internal class SearchInMemory(
    override val size: Int,
    private val points: Array<Pieces>,
    private val grads: Array<Pieces>,
) : SearchSpace {
    override val slots = points.size

    override val onCard = false

    private val all = Floats(slots * Searches.VECTORS * size)

    private val scalars = FloatArray(slots * Searches.SCALARS)

    /** What a vector of a slot is moved through, the pieces of the point being of their own places in it. */
    private val through = Floats(size)

    private fun at(slot: Int, which: Int) = (slot * Searches.VECTORS + which) * size

    override fun dots(asked: Asked) {
        for (slot in 0 until slots) {
            if (!asked.takesPart(slot)) continue
            val dot = Simd.dot(all, at(slot, asked.a(slot)), all, at(slot, asked.b(slot)), size)
            val times = asked.times(slot)
            scalars[numberOf(slot, asked.into(slot))] =
                if (times == Asked.NONE) dot else dot * scalars[numberOf(slot, times)]
        }
    }

    override fun adds(asked: Asked, c: Float, keep: Boolean) {
        for (slot in 0 until slots) {
            if (!asked.takesPart(slot)) continue
            val coef = c * multiplierOf(asked, slot, scalars)
            val onto = at(slot, asked.a(slot))
            val of = at(slot, asked.b(slot))
            if (keep) Simd.axpy(coef, all, of, all, onto, size)
            else for (k in 0 until size) all[onto + k] = coef * all[of + k]
        }
    }

    override fun scalesByRatio(asked: Asked) {
        for (slot in 0 until slots) {
            if (!asked.takesPart(slot)) continue
            val c = scalars[numberOf(slot, asked.times(slot))] / scalars[numberOf(slot, asked.into(slot))]
            val onto = at(slot, asked.a(slot))
            for (k in 0 until size) all[onto + k] = all[onto + k] * c
        }
    }

    override fun movesPieces(asked: Asked, gradient: Boolean, out: Boolean) {
        for (slot in 0 until slots) {
            if (!asked.takesPart(slot)) continue
            val pieces = if (gradient) grads[slot] else points[slot]
            val at = at(slot, asked.a(slot))
            if (out) {
                through.copy(all, at, 0, size)
                pieces.write(through)
            } else {
                pieces.read(through)
                all.copy(through, 0, at, size)
            }
        }
    }

    override fun numbers() = scalars

    override fun tell(slot: Int, which: Int, value: Float) {
        scalars[numberOf(slot, which)] = value
    }

    override fun put(slot: Int, which: Int, from: FloatArray) = all.put(from, 0, at(slot, which), size)

    override fun bring(slot: Int) = Unit

    override fun <T> holding(body: () -> T): T = body()

    override fun close() = Unit
}

/** Where the number [which] of the [slot] lies among the numbers of every search ([Searches.SCALARS] a slot). */
private fun numberOf(slot: Int, which: Int) = slot * Searches.SCALARS + which

/**
 * What the [slot] of [asked] multiplies by besides in an adding: its own number of [scalars] less another, or one where
 * it has none.
 */
private fun multiplierOf(asked: Asked, slot: Int, scalars: FloatArray): Float {
    val times = asked.times(slot)
    if (times == Asked.NONE) return 1f
    val minus = asked.into(slot)
    return scalars[numberOf(slot, times)] - if (minus == Asked.NONE) 0f else scalars[numberOf(slot, minus)]
}
