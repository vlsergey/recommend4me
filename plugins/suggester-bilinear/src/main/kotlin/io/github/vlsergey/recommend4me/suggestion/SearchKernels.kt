package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.OnCard

/**
 * THE KERNELS OF THE MOVES OF THE SEARCHES ON THE CARD (`search.cu`), compiled once of a card: the dots, the axpys and
 * the scalings of the two-loop recursion of limited-memory BFGS, every one of them of every slot of the round at once
 * and of the numbers kept where the vectors are ([SearchOnCard]).
 */
@OnCard
internal object SearchKernels {
    /** The partial sums of the dots of every slot. */
    const val PARTIALS = "dots_partials"

    /** The sum of every slot's parts, times a number of its own where it has one, into a number of its own. */
    const val TOLD = "dots_told"

    /** Of every slot: a vector plus another, times a number of its own less what is told, or times what all share. */
    const val ADD = "adds"

    /** Of every slot: its vector times one of its numbers over another. */
    const val RATIO = "scales_by_ratio"

    /** Of every slot: its vector read from the pieces of its point or its gradient, or written to them. */
    const val PIECES = "moves_pieces"

    /** A number of a slot set to what the processor tells. */
    const val SET = "scalar_set"

    private val names = listOf(PARTIALS, TOLD, ADD, RATIO, PIECES, SET)

    private var compiledFor: Cublas? = null
    private var compiled: CudaKernels? = null

    /** The blocks of threads the [n] numbers of a model take: as many partial sums of a dot a slot. */
    fun partsOf(n: Int) = (n + CudaKernels.BLOCK - 1) / CudaKernels.BLOCK

    /**
     * The kernels compiled on the card of [cublas], once of a card: without them the searches' vectors stay in the main
     * memory, the card being slower than the processor while every dot of the recursion waits for it.
     */
    fun of(cublas: Cublas): CudaKernels? {
        if (compiledFor !== cublas) {
            compiledFor = cublas
            compiled = cublas.kernels(SearchKernels::class.java.getResource("search.cu")!!.readText(), names)
        }
        return compiled
    }
}
