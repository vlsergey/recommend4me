package io.github.vlsergey.recommend4me.matrix

import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

/**
 * THE PRODUCTS OF HALVES ON THE CARD'S TENSOR CORES — of brain floating point (bfloat16: single precision's range, a
 * fraction of 8 bits) or of IEEE half precision ([Halves.IEEE]: a fraction of 10 bits, of numbers within ±65504, as the
 * vectors of the texts are kept, [HalfMatrix]) — through the handle of [cublas] and under its lock: `cublasGemmEx`, the
 * inputs two bytes a number, the result summed and written in single precision — where the single precision's products
 * are the card's cores' alone.
 */
@OnCard
class HalfProducts internal constructor(private val cublas: Cublas) {
    private val cublasGemmEx: MethodHandle by lazy {
        val int = ValueLayout.JAVA_INT
        val address = ValueLayout.ADDRESS
        Linker.nativeLinker()
            .downcallHandle(
                cublas.blas.find("cublasGemmEx").orElseThrow(),
                FunctionDescriptor.of(
                    int,
                    *arrayOf(address, int, int, int, int, int, address, address, int, int, address, int, int) +
                        arrayOf(address, address, int, int, int, int),
                ),
            )
    }

    /**
     * [Cublas.gemm] of matrices of brain floating point ([a] and [b]: two bytes a number, their offsets [aAt] and [bAt]
     * in numbers), [c] single precision, summed in single precision — by the card's tensor cores, where the single
     * precision's products are its cores' alone.
     */
    fun gemm(
        transA: Boolean,
        transB: Boolean,
        m: Int,
        n: Int,
        k: Int,
        a: Cublas.DeviceBytes,
        aAt: Long,
        lda: Int,
        b: Cublas.DeviceBytes,
        bAt: Long,
        ldb: Int,
        c: Cublas.DeviceFloats,
        cAt: Long,
        ldc: Int,
        beta: Float = 0f,
        alpha: Float = 1f,
        halves: Halves = Halves.BRAIN,
    ) {
        if (m == 0 || n == 0) return
        cublas.scalars.setAtIndex(ValueLayout.JAVA_FLOAT, 0, alpha)
        cublas.scalars.setAtIndex(ValueLayout.JAVA_FLOAT, 1, beta)
        val status =
            cublasGemmEx.invokeWithArguments(
                cublas.handle,
                if (transB) Cublas.OP_T else Cublas.OP_N,
                if (transA) Cublas.OP_T else Cublas.OP_N,
                n,
                m,
                k,
                cublas.alphaAt,
                b.at(bAt * HALF_BYTES),
                halves.type,
                ldb,
                a.at(aAt * HALF_BYTES),
                halves.type,
                lda,
                cublas.betaAt,
                c.at(cAt),
                FLOAT,
                ldc,
                COMPUTE_FLOAT,
                GEMM_DEFAULT,
            ) as Int
        check(status == 0) { "a product of halves on the card failed: cuBLAS status $status" }
    }

    /**
     * [gemm] of IEEE halves summed and written in half precision ([c]: two bytes a number, its offset [cAt] in numbers)
     * — the tensor cores' full speed, twice that of a sum in single precision on a card of the players; the last digits
     * of a sum of a thousand products go (user, 2026-11-18: "all in fp16").
     */
    fun gemmToHalves(
        transA: Boolean,
        transB: Boolean,
        m: Int,
        n: Int,
        k: Int,
        a: Cublas.DeviceBytes,
        aAt: Long,
        lda: Int,
        b: Cublas.DeviceBytes,
        bAt: Long,
        ldb: Int,
        c: Cublas.DeviceBytes,
        cAt: Long,
        ldc: Int,
    ) {
        if (m == 0 || n == 0) return
        // The scalars of a sum in half precision are halves: one and nought
        cublas.scalars.set(ValueLayout.JAVA_SHORT, 0, HALF_ONE)
        cublas.scalars.set(ValueLayout.JAVA_SHORT, Float.SIZE_BYTES.toLong(), 0)
        val status =
            cublasGemmEx.invokeWithArguments(
                cublas.handle,
                if (transB) Cublas.OP_T else Cublas.OP_N,
                if (transA) Cublas.OP_T else Cublas.OP_N,
                n,
                m,
                k,
                cublas.alphaAt,
                b.at(bAt * HALF_BYTES),
                Halves.IEEE.type,
                ldb,
                a.at(aAt * HALF_BYTES),
                Halves.IEEE.type,
                lda,
                cublas.betaAt,
                c.at(cAt * HALF_BYTES),
                Halves.IEEE.type,
                ldc,
                COMPUTE_HALF,
                GEMM_DEFAULT,
            ) as Int
        check(status == 0) { "a product of halves into halves on the card failed: cuBLAS status $status" }
    }

    private companion object {
        /** CUBLAS_COMPUTE_16F: summed in half precision. */
        const val COMPUTE_HALF = 64

        /** One in IEEE half precision. */
        const val HALF_ONE: Short = 0x3C00

        // The types and the way of cublasGemmEx: halves in, single precision out and summed, the library's own choice
        // of the algorithm (CUDA_R_32F, CUBLAS_COMPUTE_32F, CUBLAS_GEMM_DEFAULT)
        const val FLOAT = 0
        const val COMPUTE_FLOAT = 68
        const val GEMM_DEFAULT = -1

        /** The bytes of a number of brain floating point. */
        const val HALF_BYTES = 2L
    }
}

/** The numbers of two bytes a product of [HalfProducts] reads, by their type of `cublasGemmEx`. */
enum class Halves(internal val type: Int) {
    /** Brain floating point (CUDA_R_16BF): single precision's range, a fraction of 8 bits. */
    BRAIN(CUDA_R_16BF),

    /** IEEE half precision (CUDA_R_16F): a fraction of 10 bits, as [HalfMatrix] keeps them. */
    IEEE(CUDA_R_16F),
}

/** The types of `cublasGemmEx` of numbers of two bytes. */
private const val CUDA_R_16BF = 14
private const val CUDA_R_16F = 2
