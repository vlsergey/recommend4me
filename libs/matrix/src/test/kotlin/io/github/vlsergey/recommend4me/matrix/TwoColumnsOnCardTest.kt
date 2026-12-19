package io.github.vlsergey.recommend4me.matrix

import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.withLock
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag

/** Opt in with -PallTests on a CUDA checkout. Compare device-resident BF16 inputs and FP32 outputs. */
@Tag("ci")
class TwoColumnsOnCardTest {
    @Test
    fun `two-column strips agree with cuBLAS on partial tiles and language model shapes`() {
        val dir = Path.of(System.getProperty("recommend4me.local-data-dir") ?: "data", "cuda")
        assumeTrue(Files.exists(dir.resolve("nvrtc64_130_0.dll")), "no CUDA libraries with NVRTC")
        listOf("cudart64_13.dll", "cublasLt64_13.dll").forEach {
            System.load(dir.resolve(it).toAbsolutePath().toString())
        }
        val card = assertNotNull(Cublas.open(dir))
        val source = checkNotNull(javaClass.getResource("/two-columns.cu")).readText()
        check(CudaKernels.BLOCK == THREADS) { "strips expects $THREADS threads per block" }
        val kernels = assertNotNull(card.kernels(source, listOf("scales", "strips", "collect")))
        card.lock.withLock {
            val tails = ThinProduct(33, 67, 5)
            tails.cancellationCase()
            Products(card, kernels, tails).compare(tails.direct())
            // Six penalties, five folds and rank 16 in the fit. Five folds at scoring time.
            for (m in listOf(480, 80)) {
                for (n in listOf(2, 14, 10_000)) {
                    Products(card, kernels, ThinProduct(m, 1024, n)).compare()
                }
            }
        }
    }

    private class Products(
        private val card: Cublas,
        private val kernels: CudaKernels,
        private val problem: ThinProduct,
    ) {
        private val m = problem.m
        private val n = problem.n
        private val k = problem.k
        private val pairs = (n + 1L) / 2
        private val strips = (k + 2 * SIDE - 1) / (2 * SIDE)
        private val blocks = (m + SIDE - 1) / SIDE * strips * pairs
        private val partials = pairs * m * strips * 2

        fun compare(oracle: FloatArray? = null) {
            val a = problem.pack(problem.matrix)
            val b = problem.pack(problem.vectors)
            val bytes = (a.size.toLong() + b.size) * Int.SIZE_BYTES + (partials + n + 2L * m * n) * Float.SIZE_BYTES
            card.withMemory(bytes, bytes) { memory ->
                val matrix = memory.bytes(a.size.toLong() * Int.SIZE_BYTES).apply { upload(a) }
                val vectors = memory.bytes(b.size.toLong() * Int.SIZE_BYTES).apply { upload(b) }
                val scale = memory.floats(n.toLong())
                val parts = memory.floats(partials)
                val direct = memory.floats(m.toLong() * n)
                val paired = memory.floats(m.toLong() * n)
                val baseline = { card.halves.gemm(false, true, m, n, k, matrix, 0, k, vectors, 0, k, direct, 0, n) }
                val candidate = {
                    kernels.launch("scales", n.toLong() * SIDE, n, k, vectors, scale)
                    kernels.launch("strips", blocks * CudaKernels.BLOCK, m, n, k, matrix, vectors, scale, parts)
                    kernels.launch("collect", pairs * m, m, n, k, parts, scale, paired)
                }
                baseline()
                candidate()
                val reference = read(direct)
                val result = read(paired)
                val error = problem.relativeError(reference, result)
                assertTrue(error < TOLERANCE, "relative error $error for m=$m k=$k n=$n")
                if (oracle != null) {
                    assertTrue(problem.relativeError(oracle, reference) < TOLERANCE)
                    assertTrue(problem.relativeError(oracle, result) < TOLERANCE)
                    assertTrue((0 until m).all { result[it * n + 2] == 0f }, "the zero column must stay zero")
                } else measure(baseline, candidate, error)
            }
        }

        private fun read(device: Cublas.DeviceFloats): FloatArray {
            val host = Floats(m * n)
            device.download(host, 0, 0, host.count)
            return FloatArray(host.count).also { host.take(it, 0, 0, it.size) }
        }

        // Price the entire device sequence, including the scale pass, partials and final reductions.
        // The batches amortize event overhead. Alternate which implementation goes first.
        private fun measure(baseline: () -> Unit, candidate: () -> Unit, error: Double) {
            val direct = LongArray(SAMPLES)
            val paired = LongArray(SAMPLES)
            val batch = if (n <= SIDE) SMALL_BATCH else 1
            CudaEvents(card, 2).use { events ->
                fun time(run: () -> Unit): Long {
                    events.mark()
                    repeat(batch) { run() }
                    events.mark()
                    card.synchronize()
                    return events.intervals().single() / batch
                }
                for (i in -WARMUP until SAMPLES) {
                    val even = i % 2 == 0
                    val first = time(if (even) baseline else candidate)
                    val second = time(if (even) candidate else baseline)
                    if (i >= 0) {
                        direct[i] = if (even) first else second
                        paired[i] = if (even) second else first
                    }
                }
            }
            println(
                "m=$m k=$k n=$n, median ns: cuBLAS=${direct.sorted()[SAMPLES / 2]}, " +
                    "strips=${paired.sorted()[SAMPLES / 2]}, max relative L2 by column=$error"
            )
        }
    }

    private companion object {
        const val SIDE = 32
        const val THREADS = 256
        const val TOLERANCE = 1e-5
        const val WARMUP = 5
        const val SAMPLES = 11
        const val SMALL_BATCH = 16
    }
}
