package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.Simd

/**
 * ONE NUMBER OF A SEARCH WHERE ITS VECTORS ARE ([SearchSpace]): in the main memory, or in the card's own memory — the ρ
 * and the α of the two-loop recursion of limited-memory BFGS, made there by a dot and read there by an axpy, so that no
 * step of the recursion waits for the processor. Nothing reads it back: a number the search itself decides by it asks
 * for as a [SearchVector.dot], which does wait.
 *
 * The type is its own ([SearchSpace]'s [S]): the two kinds are never mixed, and no operation casts one to the other.
 */
internal interface SearchScalar {
    /** Its number, told by the processor. */
    fun set(value: Float)
}

/**
 * ONE VECTOR OF ONE MODEL'S SEARCH ([ModelSearch]) — as many numbers as a model's point has, wherever the vectors of a
 * fitting's searches lie: in the main memory ([SearchInMemory]) or on the card ([SearchOnCard]). Its operations are
 * those the search takes of them — a copy, an axpy, a dot, a scaling, and those of the numbers of the recursion where
 * they are ([SearchScalar]) — and the point and the gradient of its slot of the ensemble, read and written where that
 * ensemble's step wants them, not where this vector lies.
 *
 * The type is its own ([V]), as is that of the numbers ([S]): the two kinds of vector are never mixed, and no operation
 * casts one to the other.
 */
internal interface SearchVector<V : SearchVector<V, S>, S : SearchScalar> {
    /** The numbers of [other] copied here. */
    fun copyFrom(other: V)

    /** `this += c · other`. */
    fun add(c: Float, other: V)

    /**
     * `Σ this[q] · other[q]`, brought to the processor — which waits for the card where the vectors are there. The
     * search asks for it only where it decides by it: whether a step is of positive curvature, whether the gradient is
     * nought, whether the direction descends.
     */
    fun dot(other: V): Float

    /**
     * `Σ this[q] · other[q]`, times [times] where there is one, left in [into] — where the vectors are, so that nothing
     * waits for the card: every dot of the two-loop recursion is taken and used there.
     */
    fun dotInto(other: V, times: S?, into: S)

    /** `this *= c`. */
    fun scale(c: Float)

    /** `this += sign · (times - minus) · other`, of the numbers where they are; [minus] left out is nought. */
    fun addTimes(times: S, minus: S?, sign: Float, other: V)

    /** `this *= over / by`, of the numbers where they are. */
    fun scaleByRatio(over: S, by: S)

    /** The numbers [from] written here, in the order of the pieces ([TransposedLayout]). */
    fun put(from: FloatArray)

    /** The point of the [slot] of the ensemble read here. */
    fun readPoint(slot: Int)

    /** The gradient of the [slot] of the ensemble read here. */
    fun readGradient(slot: Int)

    /** Written as the point of the [slot] of the ensemble, where its step reads it. */
    fun writePoint(slot: Int)
}

/**
 * WHERE THE VECTORS AND THE NUMBERS OF THE SEARCHES OF ONE FITTING LIE: every search asks for its own ([vector],
 * [scalar]) and reads and writes the point and the gradient of its slot through them. On the card the point does not
 * cross the bus while the search runs — the ensemble's step finds it there and leaves its gradient there — and is
 * brought to the main memory once the search is done ([brought]); in the main memory the point and the gradient are the
 * ensemble's own pieces ([EnsemblePoint]) and there is nothing to bring. Freed by [close].
 */
internal interface SearchSpace<V : SearchVector<V, S>, S : SearchScalar> : AutoCloseable {
    /** The numbers of one model. */
    val size: Int

    /** Whether the point and the gradient are on the card: the ensemble's step neither sends nor brings them. */
    val onCard: Boolean

    /** A vector of a search's own, nought: [ModelSearch.VECTORS] of them a search, no more. */
    fun vector(): V

    /** A number of a search's own, where its vectors are: [ModelSearch.SCALARS] of them a search, no more. */
    fun scalar(): S

    /**
     * ONE ROUND OF SEARCHES: the vectors and the numbers every search of [body] asks for are its own while it runs, and
     * are the next round's again once it ends — a fitting searches the models of one penalty after another in the same
     * space ([WholeSearch]), and the searches of a round are let go with it.
     */
    fun <T> round(body: () -> T): T

    /** The point of the [slot] brought to the main memory, where the fitting reads it once the search is done. */
    fun brought(slot: Int)

    /** [body] while nothing else works on the card; of the main memory's vectors, [body] itself. */
    fun <T> holding(body: () -> T): T
}

/**
 * THE VECTORS OF THE SEARCHES IN THE MAIN MEMORY, beside the ensemble's point there ([EnsemblePoint]): a vector of its
 * own numbers ([MemoryVector]), the point and the gradient of a slot the pieces of that point — already where the
 * ensemble's step wants them, so [brought] does nothing.
 */
internal class SearchInMemory(
    override val size: Int,
    private val points: Array<Pieces>,
    private val grads: Array<Pieces>,
) : SearchSpace<MemoryVector, MemoryScalar> {
    override val onCard = false

    override fun vector() = MemoryVector(this, Floats(size))

    override fun scalar() = MemoryScalar()

    /** A round takes nothing of its own: every vector of it is its own memory, let go with it. */
    override fun <T> round(body: () -> T): T = body()

    override fun brought(slot: Int) = Unit

    override fun <T> holding(body: () -> T): T = body()

    override fun close() = Unit

    /** The pieces of the point of the [slot]. */
    internal fun point(slot: Int) = points[slot]

    /** The pieces of the gradient of the [slot]. */
    internal fun gradient(slot: Int) = grads[slot]
}

/** One number of a search in the main memory: the heap's own, where the processor reads and writes it. */
internal class MemoryScalar : SearchScalar {
    var value = 0f
        private set

    override fun set(value: Float) {
        this.value = value
    }
}

/** One vector of a search in the main memory: as many numbers off the heap, the operations SIMD's ([Simd]). */
internal class MemoryVector(private val space: SearchInMemory, private val floats: Floats) :
    SearchVector<MemoryVector, MemoryScalar> {
    private val size = space.size

    override fun copyFrom(other: MemoryVector) = floats.copy(other.floats, 0, 0, size)

    override fun add(c: Float, other: MemoryVector) = Simd.axpy(c, other.floats, 0, floats, 0, size)

    override fun dot(other: MemoryVector) = Simd.dot(floats, 0, other.floats, 0, size)

    override fun dotInto(other: MemoryVector, times: MemoryScalar?, into: MemoryScalar) {
        val dot = dot(other)
        into.set(if (times == null) dot else times.value * dot)
    }

    override fun addTimes(times: MemoryScalar, minus: MemoryScalar?, sign: Float, other: MemoryVector) =
        add(sign * (times.value - (minus?.value ?: 0f)), other)

    override fun scaleByRatio(over: MemoryScalar, by: MemoryScalar) = scale(over.value / by.value)

    override fun scale(c: Float) {
        for (k in 0 until size) floats[k] = floats[k] * c
    }

    override fun put(from: FloatArray) = floats.put(from, 0, 0, size)

    override fun readPoint(slot: Int) = space.point(slot).read(floats)

    override fun readGradient(slot: Int) = space.gradient(slot).read(floats)

    override fun writePoint(slot: Int) = space.point(slot).write(floats)
}
