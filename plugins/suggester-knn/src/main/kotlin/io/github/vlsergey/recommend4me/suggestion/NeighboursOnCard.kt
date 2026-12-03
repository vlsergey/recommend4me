package io.github.vlsergey.recommend4me.suggestion

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.NoCardRoom
import io.github.vlsergey.recommend4me.matrix.OnCard
import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.OnnxGraph
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(NeighboursOnCard::class.java)

/**
 * THE NEAREST WORKS FOUND ON THE CARD ([Neighbours]): a chunk of the works asked against every work known in one graph,
 * the likeliest of each its own operator; the processor's way when the card has no room or cannot run it.
 */
@OnCard
internal object NeighboursOnCard {
    /** The standard operators of ONNX 1.12. */
    private const val OPSET = 17

    /**
     * The nearest of every work asked by a graph on the card: a chunk of them against every work known, the [wanted]
     * likeliest of each; null without a card.
     */
    fun nearest(
        onnx: Onnx,
        asked: Floats,
        count: Int,
        known: Floats,
        size: Int,
        wanted: Int,
    ): Pair<Array<IntArray>, Array<FloatArray>>? {
        val f = OnnxGraph.FLOAT
        val graph =
            OnnxGraph("knn-nearest")
                .input("Q", f, "rows", Neighbours.DIMENSIONS)
                .supplied("Y", size.toLong(), Neighbours.DIMENSIONS.toLong())
                .constant("K", longArrayOf(wanted.toLong()), 1)
                .node("Gemm", listOf("Q", "Y"), listOf("S"), mapOf("transB" to 1))
                .node(
                    "TopK",
                    listOf("S", "K"),
                    listOf("likeness", "rows_found"),
                    mapOf("axis" to 1L, "largest" to 1L, "sorted" to 1L),
                )
                .output("likeness", f, "rows", wanted)
                .output("rows_found", OnnxGraph.INT64, "rows", wanted)
                .bytes(OPSET)
        // The card's memory of the work: the works known, and of every work asked its likeness to each of them
        // (S), counted twice for what TopK makes of it, its row and what it finds
        val all = size.toLong() * Neighbours.DIMENSIONS * Float.SIZE_BYTES
        val row = (2L * size + Neighbours.DIMENSIONS) * Float.SIZE_BYTES + wanted * (Float.SIZE_BYTES + Long.SIZE_BYTES)
        val free = onnx.freeOnCard() ?: return onCardWithin(onnx, graph, known, size, asked, count, Neighbours.CHUNK)
        return try {
            free.withRoom(all + row, all + Neighbours.CHUNK * row) { room ->
                val chunk = minOf(Neighbours.CHUNK.toLong(), (room - all) / row).toInt()
                onCardWithin(onnx, graph, known, size, asked, count, chunk)
            }
        } catch (e: NoCardRoom) {
            log.info("no room on the card for the nearest works ({}): the processor finds them", e.message)
            null
        }
    }

    /**
     * The nearest of every work asked by the [graph] on the card, [chunk] works asked for at once, the works known the
     * [size] rows of [known] made its constant; null when the card cannot run it.
     */
    private fun onCardWithin(
        onnx: Onnx,
        graph: ByteArray,
        known: Floats,
        size: Int,
        asked: Floats,
        count: Int,
        chunk: Int,
    ): Pair<Array<IntArray>, Array<FloatArray>>? {
        val all =
            OnnxTensor.createTensor(
                onnx.env,
                known.buffer(0, size * Neighbours.DIMENSIONS),
                longArrayOf(size.toLong(), Neighbours.DIMENSIONS.toLong()),
            )
        val session = onnx.onCard(graph, mapOf("Y" to all)) ?: return null.also { all.close() }
        return try {
            byChunksOnCard(onnx, session, asked, count, chunk)
        } catch (e: OrtException) {
            log.warn("the nearest works could not be found on the card, the processor finds them: {}", e.message)
            null
        } finally {
            session.close()
            all.close()
        }
    }

    /**
     * Every asked work's nearest by the graph of [session] on the card, [chunk] works asked for at once: their rows and
     * likenesses, the nearest first.
     */
    private fun byChunksOnCard(
        onnx: Onnx,
        session: OrtSession,
        asked: Floats,
        count: Int,
        chunk: Int,
    ): Pair<Array<IntArray>, Array<FloatArray>> {
        val rows = Array(count) { IntArray(0) }
        val likeness = Array(count) { FloatArray(0) }
        val read = FloatArray(chunk * Neighbours.DIMENSIONS)
        var from = 0
        while (from < count) {
            val n = minOf(chunk, count - from)
            asked.take(read, 0, from * Neighbours.DIMENSIONS, n * Neighbours.DIMENSIONS)
            val buffer =
                ByteBuffer.allocateDirect(n * Neighbours.DIMENSIONS * Float.SIZE_BYTES)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer()
            buffer.put(read, 0, n * Neighbours.DIMENSIONS).flip()
            OnnxTensor.createTensor(onnx.env, buffer, longArrayOf(n.toLong(), Neighbours.DIMENSIONS.toLong())).use { q
                ->
                session.run(mapOf("Q" to q)).use { result ->
                    @Suppress("UNCHECKED_CAST") val values = result.get(0).value as Array<FloatArray>
                    @Suppress("UNCHECKED_CAST") val indices = result.get(1).value as Array<LongArray>
                    for (r in 0 until n) {
                        likeness[from + r] = values[r]
                        rows[from + r] = IntArray(indices[r].size) { indices[r][it].toInt() }
                    }
                }
            }
            from += n
        }
        return rows to likeness
    }
}
