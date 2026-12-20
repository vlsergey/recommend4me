package io.github.vlsergey.recommend4me.onnx

import ai.onnxruntime.OnnxTensor
import io.github.vlsergey.recommend4me.matrix.CardHealth
import java.nio.FloatBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir

/**
 * The card set aside by the user (the background paused): the sessions kept are closed — not under a run holding one,
 * but as it ends — and a graph asked for afterwards is opened again and runs; given back, the same. A card of its own,
 * not the process's.
 */
class CardAsideTest {
    @TempDir lateinit var dir: Path

    @Test
    fun `the sessions kept are closed once no run holds one, and opened again as they are asked for`() {
        Files.write(
            dir.resolve(GRAPH),
            OnnxGraph("double")
                .input("x", OnnxGraph.FLOAT, 4)
                .output("y", OnnxGraph.FLOAT, 4)
                .node("Add", listOf("x", "x"), listOf("y"))
                .bytes(OPSET),
        )
        val card = CardHealth()
        val onnx = Onnx(dir, card = card)
        var held: GraphRun? = null
        fun run(during: () -> Unit = {}): List<Float> {
            var out = emptyList<Float>()
            onnx.inBatches(
                OnnxModel(GRAPH, Files.size(dir.resolve(GRAPH))),
                listOf(0),
                { 1 },
                Batching(1, 1, 1, RunMemory(0, 0, 0)),
            ) { _, graph ->
                during()
                held = graph
                out = graph.floats(input(onnx)).single().toList()
            }
            return out
        }

        assertEquals(DOUBLED, run())
        // Set aside while a run holds the session: it runs to its end, the session closed after it
        assertEquals(DOUBLED, run { card.setAside(true) })
        assertFailsWith<IllegalStateException> { held!!.floats(input(onnx)) }
        assertEquals(DOUBLED, run())
        card.setAside(false)
        assertFailsWith<IllegalStateException> { held!!.floats(input(onnx)) }
        assertEquals(DOUBLED, run())
    }

    private fun input(onnx: Onnx) =
        mapOf("x" to OnnxTensor.createTensor(onnx.env, FloatBuffer.wrap(floatArrayOf(1f, 2f, 3f, 4f)), longArrayOf(4)))

    private companion object {
        const val GRAPH = "double.onnx"
        const val OPSET = 18
        val DOUBLED = listOf(2f, 4f, 6f, 8f)
    }
}
