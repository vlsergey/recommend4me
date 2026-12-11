package io.github.vlsergey.recommend4me.matrix

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

/**
 * THE ARCHITECTURE OF THE CARD THE WORK RUNS ON: its compute capability, as the CUDA runtime tells it
 * (`cudaDeviceGetAttribute`) — "12.0" of a Blackwell, "8.6" of an Ampere. A library chooses its kernels by it, so what
 * a run of a graph takes of the card is measured of one architecture and holds for another of the same capability
 * alone: ONNX Runtime's fused attention has a kernel that never holds the scores of every pair of pieces at once, where
 * the one before it held them and took the square of the length (`RunMemoryRecord`).
 */
@OnCard
class CardCapability internal constructor(private val runtime: SymbolLookup) {
    private val getAttribute: MethodHandle by lazy {
        Linker.nativeLinker()
            .downcallHandle(
                runtime.find("cudaDeviceGetAttribute").orElseThrow(),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS,
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT,
                ),
            )
    }

    /** The attribute [of] of the card the work runs on (`cudaDevAttr…`). */
    private fun attribute(of: Int): Int =
        Arena.ofConfined().use { arena ->
            val out = arena.allocate(ValueLayout.JAVA_INT)
            check((getAttribute.invokeExact(out, of, FIRST_CARD) as Int) == 0) { "the card tells no attribute $of" }
            out.get(ValueLayout.JAVA_INT, 0)
        }

    /** The capability as a record of a measure names the card: its major and minor, "12.0". */
    override fun toString(): String = "${attribute(CAPABILITY_MAJOR)}.${attribute(CAPABILITY_MINOR)}"

    private companion object {
        /** `cudaDevAttrComputeCapabilityMajor` of the CUDA runtime's attributes, and `…Minor` beside it. */
        private const val CAPABILITY_MAJOR = 75
        private const val CAPABILITY_MINOR = 76

        /** The card the application works on: the first of the machine, as every call of the runtime takes it. */
        private const val FIRST_CARD = 0
    }
}
