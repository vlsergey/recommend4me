package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.OnCard
import kotlin.concurrent.withLock

/**
 * THE VECTORS OF THE SEARCHES OF A FITTING ON THE CARD, beside the point and the gradient of every slot already there
 * ([SlotsOnCard]): every vector of every search in one block of the card's memory of their own, freed with it
 * ([close]); the dots, the axpys and the scalings cuBLAS's, the point and the gradient gathered and scattered on the
 * card, never over the bus. The point crosses it once a group of models, brought to the main memory where the fitting
 * reads the minimum ([brought]).
 *
 * The search of a model's minimum was on the processor while its loss and its gradient were made here (2026-12-09, of a
 * fitting of every field of the books that took 15 minutes): of ficbook's pairings, 38 of its 121 seconds went on the
 * moves of the points — the two-loop recursion over ten remembered steps, every one of them a vector of the model's own
 * 434 thousand numbers — and the point and its gradient crossed the bus twice a step besides.
 *
 * A model of [size] numbers takes [ModelSearch.VECTORS] vectors of them a slot: 42 MB of the card a slot of ficbook's
 * pairings, 208 MB of its five folds. A card without room for them refuses the block
 * ([NoCardRoom][io.github.vlsergey.recommend4me.matrix.NoCardRoom]) and the vectors stay in the main memory
 * ([SearchInMemory]).
 */
@OnCard
internal class SearchOnCard(
    internal val cublas: Cublas,
    /** The kernels of the moves there ([SearchKernels]): the dots and the axpys of the numbers of the card. */
    internal val kernels: CudaKernels,
    /** The point and the gradient of every slot on the card, where the ensemble's step reads and leaves them. */
    internal val slots: SlotsOnCard,
    /** Where a slot's point is brought: the pieces of the ensemble's point in the main memory. */
    private val hosts: Array<Pieces>,
) : SearchSpace<CardVector, CardScalar> {
    override val size = slots.size

    override val onCard = true

    private val room = CardRoom(cublas)

    /** Every vector of every search, one after another: the room for them taken at once, or refused at once. */
    internal val all = room.floats(hosts.size.toLong() * ModelSearch.VECTORS * size)

    /** Every number of every search, one after another: the ρ and the α of the recursions of a round. */
    internal val scalars = room.floats(hosts.size.toLong() * ModelSearch.SCALARS)

    /**
     * The partial sums of a dot, one of every block of its numbers: one place for them all, the searches of a round
     * taking their dots one after another on the one stream of the card.
     */
    internal val partials = room.floats(SearchKernels.partsOf(size).toLong())

    /** How many partial sums a dot of a model's numbers writes. */
    internal val parts = SearchKernels.partsOf(size)

    /** What the numbers of [CardVector.put] are sent through: one thread at a time on the card. */
    private val through = Floats(size)

    private var made = 0L
    private var told = 0L

    override fun <T> round(body: () -> T): T {
        made = 0
        told = 0
        return body()
    }

    override fun vector(): CardVector {
        check(made < hosts.size.toLong() * ModelSearch.VECTORS) {
            "more vectors than the searches of a round were given"
        }
        val at = made * size
        made++
        all.zero(at, size.toLong())
        return CardVector(this, at)
    }

    override fun scalar(): CardScalar {
        check(told < hosts.size.toLong() * ModelSearch.SCALARS) {
            "more numbers than the searches of a round were given"
        }
        val at = told.toInt()
        told++
        return CardScalar(this, at)
    }

    override fun brought(slot: Int) = slots.bringPoint(slot, hosts[slot])

    override fun <T> holding(body: () -> T): T = cublas.lock.withLock(body)

    override fun close() = room.close()

    /** The numbers [from] sent to [at]. */
    internal fun sent(from: FloatArray, at: Long) {
        through.put(from, 0, 0, size)
        all.upload(through, 0, at, size)
    }

    /** The [pieces] of the [slot] — of the point or of the gradient — gathered at [at], one after another. */
    internal fun gathered(pieces: List<Cublas.DeviceFloats>, slot: Int, at: Long) {
        var k = at
        pieces.forEachIndexed { q, piece ->
            val n = slots.sizes[q]
            all.copyFrom(piece, slot.toLong() * n, k, n)
            k += n
        }
    }

    /** The numbers at [at] scattered over the pieces of the point of the [slot]. */
    internal fun scattered(slot: Int, at: Long) {
        var k = at
        slots.point.forEachIndexed { q, piece ->
            val n = slots.sizes[q]
            piece.copyFrom(all, k, slot.toLong() * n, n)
            k += n
        }
    }
}

/**
 * One number of a search in the card's own memory, at [at] of the block of them all ([SearchOnCard]): a dot of the
 * recursion leaves its sum there and the axpy that follows reads it there, so neither waits for the processor. Set by a
 * kernel of one thread, so that a number the processor tells takes no copy of its own either.
 */
@OnCard
internal class CardScalar(private val space: SearchOnCard, internal val at: Int) : SearchScalar {
    override fun set(value: Float) = space.kernels.launch(SearchKernels.SET, 1, space.scalars, at, value)
}

/** One vector of a search on the card: the numbers of a model at [at] of the block of them all ([SearchOnCard]). */
@OnCard
internal class CardVector(private val space: SearchOnCard, private val at: Long) :
    SearchVector<CardVector, CardScalar> {
    private val all = space.all
    private val size = space.size

    override fun copyFrom(other: CardVector) = all.copyFrom(all, other.at, at, size)

    override fun add(c: Float, other: CardVector) = space.cublas.axpy(c, all, other.at, all, at, size)

    override fun dot(other: CardVector) = space.cublas.dot(all, at, all, other.at, size)

    override fun dotInto(other: CardVector, times: CardScalar?, into: CardScalar) {
        space.kernels.launch(
            SearchKernels.PARTIALS,
            size.toLong(),
            all.at(at),
            all.at(other.at),
            size.toLong(),
            space.partials,
        )
        space.kernels.launch(
            SearchKernels.TOLD,
            1,
            space.partials,
            space.parts,
            space.scalars,
            times?.at ?: NOWHERE,
            into.at,
        )
    }

    override fun addTimes(times: CardScalar, minus: CardScalar?, sign: Float, other: CardVector) =
        space.kernels.launch(
            SearchKernels.ADD,
            size.toLong(),
            all.at(at),
            all.at(other.at),
            size.toLong(),
            space.scalars,
            times.at,
            minus?.at ?: NOWHERE,
            sign,
        )

    override fun scaleByRatio(over: CardScalar, by: CardScalar) {
        val n = size.toLong()
        space.kernels.launch(SearchKernels.RATIO, n, all.at(at), n, space.scalars, over.at, by.at)
    }

    override fun scale(c: Float) = space.cublas.scale(c, all, at, size)

    override fun put(from: FloatArray) = space.sent(from, at)

    override fun readPoint(slot: Int) = space.gathered(space.slots.point, slot, at)

    override fun readGradient(slot: Int) = space.gathered(space.slots.gradient, slot, at)

    override fun writePoint(slot: Int) = space.scattered(slot, at)

    private companion object {
        /** A number of nowhere, as the kernels read it: no multiplier of a dot, nothing taken from an axpy's own. */
        const val NOWHERE = -1
    }
}
