package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.OnCard
import kotlin.concurrent.withLock

/**
 * THE VECTORS AND THE NUMBERS OF THE SEARCHES OF A FITTING ON THE CARD, beside the point and the gradient of every slot
 * already there ([SlotsOnCard]): every vector of every search in one block of the card's memory of their own, freed
 * with it ([close]), and every number of the two-loop recursion beside them. One launch of a kernel of ours
 * (`search.cu`) does an operation of every slot of the round, and the numbers of them all are brought to the processor
 * by one copy ([numbers]) — twice a step of the searches, where their rule decides.
 *
 * The search of a model's minimum was on the processor while its loss and its gradient were made here (2026-12-09, of a
 * fitting of every field of the books that took 15 minutes): of ficbook's pairings, 38 of its 121 seconds went on the
 * moves of the points — the two-loop recursion over ten remembered steps, every one of them a vector of the model's own
 * 434 thousand numbers — and the point and its gradient crossed the bus twice a step besides. Taking them here was no
 * gain until the waits for the processor went with them ([Searches], SearchMovesBench).
 *
 * A model of [size] numbers takes [Searches.VECTORS] vectors of them a slot: 42 MB of the card a slot of ficbook's
 * pairings, 208 MB of its five folds. A card without room for them refuses the block
 * ([NoCardRoom][io.github.vlsergey.recommend4me.matrix.NoCardRoom]) and the vectors stay in the main memory
 * ([SearchInMemory]).
 */
@OnCard
internal class SearchOnCard(
    private val cublas: Cublas,
    /** The kernels of the moves there ([SearchKernels]): without them the card is slower than the processor. */
    private val kernels: CudaKernels,
    /** The point and the gradient of every slot on the card, where the ensemble's step reads and leaves them. */
    private val onCardSlots: SlotsOnCard,
    /** Where a slot's point is brought: the pieces of the ensemble's point in the main memory. */
    private val hosts: Array<Pieces>,
) : SearchSpace {
    override val size = onCardSlots.size

    override val slots = hosts.size

    override val onCard = true

    init {
        require(onCardSlots.sizes.size == PIECES) { "a model of ${onCardSlots.sizes.size} pieces, not $PIECES" }
    }

    private val room = CardRoom(cublas)

    /** How many numbers every vector of every search takes: the room for them taken at once, or refused at once. */
    private val whole = slots.toLong() * Searches.VECTORS * size

    /** Every vector of every search, one after another. */
    private val all = room.floats(whole).also { it.zero(0, whole) }

    /** Every number of every search, one after another: the ρ and the α of the recursions, and what the rule reads. */
    private val scalars =
        room.floats(slots.toLong() * Searches.SCALARS).also { it.zero(0, slots.toLong() * Searches.SCALARS) }

    /** The blocks of threads a vector of a model takes: as many partial sums of a dot a slot. */
    private val blocksEach = SearchKernels.partsOf(size)

    /** The partial sums of the dots of a round, a slot's own one after another. */
    private val partials = room.floats(slots.toLong() * blocksEach)

    /** Where the numbers of them all are brought: the one place the processor waits for the card. */
    private val brought = Floats(slots * Searches.SCALARS)

    private val told = FloatArray(slots * Searches.SCALARS)

    /** What the numbers of [put] are sent through. */
    private val through = Floats(size)

    /** The threads of an operation over every slot: a thread every number of every slot's vector. */
    private val threads = slots.toLong() * blocksEach * CudaKernels.BLOCK

    /** The arguments of the launch at hand, this one list of them for every launch there is. */
    private val args = ArrayList<Any>(ARGS_AT_MOST)

    override fun dots(asked: Asked) {
        if (!asked.any) return
        args.of(all, size.toLong(), Searches.VECTORS, blocksEach, partials)
        launched(SearchKernels.PARTIALS, threads, asked)
        args.of(partials, blocksEach, scalars, Searches.SCALARS)
        launched(SearchKernels.TOLD, slots.toLong() * CudaKernels.BLOCK, asked)
    }

    override fun adds(asked: Asked, c: Float, keep: Boolean) {
        if (!asked.any) return
        args.of(all, size.toLong(), Searches.VECTORS, blocksEach, scalars, Searches.SCALARS, c, if (keep) 1 else 0)
        launched(SearchKernels.ADD, threads, asked)
    }

    override fun scalesByRatio(asked: Asked) {
        if (!asked.any) return
        args.of(all, size.toLong(), Searches.VECTORS, blocksEach, scalars, Searches.SCALARS)
        launched(SearchKernels.RATIO, threads, asked)
    }

    override fun movesPieces(asked: Asked, gradient: Boolean, out: Boolean) {
        if (!asked.any) return
        val pieces = if (gradient) onCardSlots.gradient else onCardSlots.point
        args.of(all, size.toLong(), Searches.VECTORS, blocksEach)
        pieces.forEach { args.add(it) }
        for (q in 0 until onCardSlots.sizes.size - 1) args.add(onCardSlots.sizes[q])
        args.add(if (out) 1 else 0)
        launched(SearchKernels.PIECES, threads, asked)
    }

    override fun numbers(): FloatArray {
        scalars.download(brought, 0, 0, slots * Searches.SCALARS)
        for (k in told.indices) told[k] = brought[k]
        return told
    }

    override fun tell(slot: Int, which: Int, value: Float) =
        kernels.launch(SearchKernels.SET, 1, scalars, slot * Searches.SCALARS + which, value)

    override fun put(slot: Int, which: Int, from: FloatArray) {
        through.put(from, 0, 0, size)
        all.upload(through, 0, (slot.toLong() * Searches.VECTORS + which) * size, size)
    }

    override fun bring(slot: Int) = onCardSlots.bringPoint(slot, hosts[slot])

    override fun <T> holding(body: () -> T): T = cublas.lock.withLock(body)

    override fun close() = room.close()

    /**
     * The kernel [name] over [threads] threads launched of the arguments put in [args] and of what every slot of
     * [asked] does, last: of every slot the kernels are compiled for, nothing of those the round has not.
     */
    private fun launched(name: String, threads: Long, asked: Asked) {
        for (slot in 0 until SLOTS_AT_MOST) args.add(if (slot < slots) asked.part(slot) else 0)
        kernels.launch(name, threads, args)
    }

    private companion object {
        /** The pieces of a model's point, as the kernel of their moves takes them (`moves_pieces`). */
        const val PIECES = 5

        /** The slots of a round the kernels are compiled for (`SLOTS` of `search.cu`). */
        const val SLOTS_AT_MOST = 8

        /** The arguments of the longest launch: of the pieces moved, ten of its own and the slots. */
        const val ARGS_AT_MOST = 24
    }
}

/** The arguments of a launch: the list of them emptied and filled anew, nothing of it allocated. */
private fun MutableList<Any>.of(vararg args: Any) {
    clear()
    args.forEach { add(it) }
}
