package io.github.vlsergey.recommend4me.onnx

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import io.github.vlsergey.recommend4me.matrix.CardHealth
import io.github.vlsergey.recommend4me.matrix.CardLost
import io.github.vlsergey.recommend4me.matrix.Cublas
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.nio.FloatBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag

/**
 * THE CARD LOST TO THE PROCESS BY A STICKY ERROR: a kernel writing where it must not leaves the process's context of
 * the card broken (CUDA error 700) — ONNX Runtime fails as the application's did (2026-11-29); the card's free memory
 * asked next tells the card lost ([CardHealth], [CardLost]: the work on the processor). And why the application starts
 * itself again rather than reset the card: the device reset (`cudaDeviceReset`), ONNX Runtime opens no session on the
 * card again — cuDNN's state of the process stays broken. Of the card alone, its context broken for the rest of the
 * process: a process of its own (the build forks every class).
 */
@Tag("ci")
class CardResetTest {

    @Test
    fun `an illegal access loses the card to the process, a reset does not bring ONNX Runtime back`() {
        val data = Path.of(System.getProperty("recommend4me.local-data-dir") ?: "data")
        val cuda = data.resolve("cuda")
        assumeTrue(Files.exists(cuda.resolve("nvrtc64_130_0.dll")), "no CUDA libraries with NVRTC")
        val onnx = Onnx(data.resolve("models"), gpu = true)
        val graph =
            OnnxGraph("double")
                .input("x", OnnxGraph.FLOAT, 4)
                .output("y", OnnxGraph.FLOAT, 4)
                .node("Add", listOf("x", "x"), listOf("y"))
                .bytes(OPSET)
        fun run(session: OrtSession): List<Float> =
            OnnxTensor.createTensor(onnx.env, FloatBuffer.wrap(floatArrayOf(1f, 2f, 3f, 4f)), longArrayOf(4)).use { x ->
                session.run(mapOf("x" to x)).use { r -> (r[0].value as FloatArray).toList() }
            }
        val first = onnx.onCard(graph)
        assumeTrue(first != null, "no card")
        assertEquals(listOf(2f, 4f, 6f, 8f), run(first!!))
        val cublas = Cublas.open(cuda)!!
        assertNull(CardHealth.PROCESS.lost)
        cublas.free.bytes()

        // A kernel writing at an address of nothing: the context of the card broken, a sticky error
        val kernels = cublas.kernels(BAD, listOf("bad"))!!
        kernels.launch("bad", 1L)
        assertFailsWith<IllegalStateException> { cublas.synchronize() }
        // ONNX Runtime fails as well, as the application's did
        assertFailsWith<ai.onnxruntime.OrtException> { run(first) }
        // The card's free memory asked next: the card lost, told once, every asking after it the same
        assertFailsWith<CardLost> { cublas.free.bytes() }
        assertEquals(CUDA_ILLEGAL_ADDRESS, CardHealth.PROCESS.lost?.status)
        assertFailsWith<CardLost> { cublas.free.bytes() }

        // Every session closed and the device reset, the context is made anew — but ONNX Runtime opens no session on
        // the card again, on this thread nor another: what is left is a new process
        first.close()
        assertEquals(0, deviceReset(cuda))
        var again: OrtSession? = null
        Thread { again = onnx.onCard(graph) }
            .apply {
                start()
                join()
            }
        assertNull(again)
    }

    private fun deviceReset(cuda: Path): Int =
        Linker.nativeLinker()
            .downcallHandle(
                SymbolLookup.libraryLookup(cuda.resolve("cudart64_13.dll"), Arena.global())
                    .find("cudaDeviceReset")
                    .orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT),
            )
            .invokeExact() as Int

    private companion object {
        const val OPSET = 18

        /** cudaErrorIllegalAddress: the error of the application's loss of 2026-11-29. */
        const val CUDA_ILLEGAL_ADDRESS = 700

        val BAD =
            """
            extern "C" __global__ void bad() {
                *((volatile float*) 0x10) = 1.0f;
            }
            """
                .trimIndent()
    }
}
