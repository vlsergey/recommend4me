package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.OnCard

/**
 * THE KERNELS OF THE MOVES OF A SEARCH ON THE CARD (`search.cu`), made once for a card: the dots of the two-loop
 * recursion of limited-memory BFGS, which leave their sums in the card's own memory, and the axpys and the scaling that
 * read their multipliers there — cuBLAS hands a dot's sum to the processor instead, and the processor waits for the
 * card at every one of them. Null where they cannot be made (no NVRTC beside the libraries), and then the vectors of
 * the searches stay in the main memory ([SearchInMemory]).
 */
@OnCard
internal object SearchKernels {
    /** The partial sums of a dot, one of every block of [CudaKernels.BLOCK] numbers. */
    const val PARTIALS = "dot_partials"

    /** The sum of the partials, times a number of the card's, into a number of the card's. */
    const val TOLD = "dot_told"

    /** `d += sign · (times - minus) · v`, the two numbers the card's own. */
    const val ADD = "add_times"

    /** `d *= over / by`, the two numbers the card's own. */
    const val RATIO = "scale_by_ratio"

    /** A number of the card's own set to what the processor tells, without a copy of its own. */
    const val SET = "scalar_set"

    private val names = listOf(PARTIALS, TOLD, ADD, RATIO, SET)

    private var compiledFor: Cublas? = null
    private var compiled: CudaKernels? = null

    /** The blocks a dot of [n] numbers takes: as many partial sums as it writes. */
    fun partsOf(n: Int) = (n + CudaKernels.BLOCK - 1) / CudaKernels.BLOCK

    /** The kernels for the card of [cublas]; null when they cannot be made. */
    @Synchronized
    fun of(cublas: Cublas): CudaKernels? {
        if (compiledFor !== cublas) {
            compiledFor = cublas
            compiled = cublas.kernels(SearchKernels::class.java.getResource("search.cu")!!.readText(), names)
        }
        return compiled
    }
}
