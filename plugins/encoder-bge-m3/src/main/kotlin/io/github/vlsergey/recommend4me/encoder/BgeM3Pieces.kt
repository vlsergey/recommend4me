package io.github.vlsergey.recommend4me.encoder

import ai.onnxruntime.OnnxTensor
import io.github.vlsergey.recommend4me.onnx.Batching
import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.OnnxModel
import io.github.vlsergey.recommend4me.onnx.OnnxSplice
import io.github.vlsergey.recommend4me.onnx.PiecesOutput
import io.github.vlsergey.recommend4me.onnx.rowsAndPieces
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.math.sqrt

/**
 * THE VECTOR OF EVERY PIECE BY bge-m3's ColBERT HEAD (`colbert_linear`, BAAI/bge-m3, MIT): the last hidden state of
 * every piece of a window multiplied by the head's matrix and its bias added — what bge-m3 was trained to match a
 * query's pieces with a passage's by, every one with its best (MaxSim) —: W·h + b, on the card, in the graph of the
 * model ([OnnxSplice.withOutputs]). A piece is read in the window where it stands farthest from an edge.
 *
 * The head is its file beside the model's ([HEAD]), as published: a PyTorch archive whose two tensors, the weight
 * [out, in] and the bias, are read as the raw bytes they are kept as — nothing of the archive is run.
 */
internal class BgeM3Pieces(private val onnx: Onnx, private val encoder: BgeM3Encoder) : PieceEncoder {

    override fun ready(): Boolean = encoder.ready() && onnx.has(HEAD)

    /** The head's weight, [out, in] row after row, and its bias. */
    private val head: Pair<FloatArray, FloatArray> by lazy { readHead(onnx.path(HEAD)) }

    /**
     * Of every text asked, the pieces of the windows asked — of those the encoder cuts the text into —, a piece read in
     * the window where it stands farthest from an edge: the windows of every text run together.
     */
    override fun encode(asked: List<PiecesAsked>): List<TextPieces> {
        val written = asked.indices.filter { asked[it].text.isNotBlank() }
        val ids = encoder.cutOf(written.map { asked[it].text }).map { it.ids }
        // Of every text, its windows asked, as the encoder cuts it
        val chunks = ids.mapIndexed { k, own ->
            val all = encoder.scenesOf(own.size)
            val range = asked[written[k]].windows
            all.subList(range.first.coerceIn(0, all.size), (range.last + 1).coerceIn(0, all.size))
        }
        // Every window of every text, the text it is of and where in it it begins
        val windows = ArrayList<LongArray>()
        val owner = ArrayList<Int>()
        val begins = ArrayList<Int>()
        ids.forEachIndexed { k, own ->
            chunks[k].forEach { chunk ->
                windows +=
                    longArrayOf(encoder.bos) +
                        LongArray(chunk.count()) { own[chunk.first + it] } +
                        longArrayOf(encoder.eos)
                owner += k
                begins += chunk.first
            }
        }
        val pieces = run(windows)
        val byText = written.withIndex().associate { (k, t) -> t to k }
        return asked.indices.map { t ->
            val k = byText[t]
            if (k == null || chunks[k].isEmpty()) return@map TextPieces(0, emptyList())
            val first = chunks[k].first().first
            val n = chunks[k].maxOf { it.last + 1 } - first
            val best = arrayOfNulls<FloatArray>(n)
            val margin = IntArray(n) { -1 }
            windows.indices
                .filter { owner[it] == k }
                .forEach { w ->
                    val from = begins[w] - first
                    val len = windows[w].size - 2
                    for (j in 0 until len) {
                        val m = minOf(j, len - 1 - j)
                        if (m > margin[from + j]) {
                            margin[from + j] = m
                            best[from + j] = pieces[w][j + 1]
                        }
                    }
                }
            TextPieces(first, best.map { unit(it!!) })
        }
    }

    override fun query(lines: List<String>): List<List<FloatArray>> {
        val ids = encoder.piecesOf(lines)
        val asked = lines.indices.filter { lines[it].isNotBlank() && ids[it].isNotEmpty() }
        val windows = asked.map {
            val own = ids[it]
            longArrayOf(encoder.bos) + own.copyOf(minOf(own.size, LINE)) + longArrayOf(encoder.eos)
        }
        val pieces = run(windows)
        val byLine = asked.withIndex().associate { (k, line) -> line to k }
        return lines.indices.map { line ->
            val k = byLine[line] ?: return@map emptyList()
            (1 until windows[k].size - 1).map { unit(pieces[k][it]) }
        }
    }

    override fun pieceSpans(text: String): List<IntRange?> =
        if (text.isBlank()) emptyList()
        else encoder.tokenizer.encode(text, false, false).charTokenSpans.map { it?.let { s -> s.start until s.end } }

    /**
     * Of every window, every piece's vector: the windows sorted by length, so a batch is padded to a length near its
     * own.
     */
    private fun run(windows: List<LongArray>): List<Array<FloatArray>> {
        if (windows.isEmpty()) return emptyList()
        val pieces = arrayOfNulls<Array<FloatArray>>(windows.size)
        val order = windows.indices.sortedBy { windows[it].size }
        // The pieces' output besides the model's: a float of every number of every piece
        val out = BgeM3Encoder.DIM.toLong() * Float.SIZE_BYTES
        val batching = with(BgeM3Encoder.BATCHING) { Batching(cardRows, cpuRows, page, memory.withOutput(out)) }
        onnx.inBatches(graph, order, { windows[it].size }, batching) { batch, run ->
            val len = batch.maxOf { windows[it].size }
            val ids = LongArray(batch.size * len) { BgeM3Encoder.PAD }
            val mask = LongArray(batch.size * len)
            batch.forEachIndexed { r, w ->
                windows[w].forEachIndexed { j, id ->
                    ids[r * len + j] = id
                    mask[r * len + j] = 1
                }
            }
            val shape = longArrayOf(batch.size.toLong(), len.toLong())
            val inputs =
                mapOf(
                    "input_ids" to OnnxTensor.createTensor(onnx.env, LongBuffer.wrap(ids), shape),
                    "attention_mask" to OnnxTensor.createTensor(onnx.env, LongBuffer.wrap(mask), shape),
                )
            val (_, each) = run.rowsAndPieces(inputs, BgeM3Encoder.FIRST_PIECE_OUTPUT, PIECES_OUTPUT)
            batch.forEachIndexed { r, w -> pieces[w] = each[r] }
        }
        return pieces.map { it!! }
    }

    /** The graph of the pieces, made of the model when it is first asked for: the head's output beside the model's. */
    private val graph: OnnxModel by lazy {
        onnx.madeOf(GRAPH.name, BgeM3Encoder.MODEL) {
            val (weight, bias) = head
            // The head [out, in] as the graph multiplies a piece's row by it, [in, out]
            val matrix = FloatArray(WIDTH * WIDTH)
            for (o in 0 until WIDTH) for (i in 0 until WIDTH) matrix[i * WIDTH + o] = weight[o * WIDTH + i]
            OnnxSplice.withOutputs(
                it,
                BgeM3Encoder.HIDDEN_STATE,
                BgeM3Encoder.FIRST_PIECE_OUTPUT,
                PiecesOutput(PIECES_OUTPUT, matrix, bias),
            )
        }
        GRAPH
    }

    private fun unit(v: FloatArray): FloatArray {
        var n = 0.0
        for (x in v) n += x.toDouble() * x
        n = sqrt(n)
        return if (n > 0) FloatArray(v.size) { (v[it] / n).toFloat() } else v
    }

    companion object {
        /** The head's file beside the model's, as BAAI publishes it (`colbert_linear.pt`). */
        const val HEAD = "bge-m3-colbert-linear.pt"

        /** The graph of the pieces. */
        internal val GRAPH = OnnxModel("bge-m3-pieces-head", BgeM3Encoder.FIRST_PIECE.bytes + 2_100_674L)

        /** The numbers of a piece's vector. */
        private const val WIDTH = BgeM3Encoder.DIM
        private const val PIECES_OUTPUT = "pieces"

        /** The pieces of a line searched for read at most: one window. */
        private const val LINE = BgeM3Encoder.SCENE - 2

        /**
         * The weight [out, in] and the bias of the head, of their raw bytes: half precision, or single by their size.
         */
        private fun readHead(file: Path): Pair<FloatArray, FloatArray> =
            ZipFile(file.toFile()).use { zip ->
                fun tensor(suffix: String, count: Int): FloatArray {
                    val entry = zip.entries().asSequence().first { it.name.endsWith(suffix) }
                    val bytes = zip.getInputStream(entry).readAllBytes()
                    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    return if (bytes.size == count * Float.SIZE_BYTES) FloatArray(count) { buffer.getFloat() }
                    else FloatArray(count) { java.lang.Float.float16ToFloat(buffer.getShort()) }
                }
                tensor(WEIGHT, BgeM3Encoder.DIM * BgeM3Encoder.DIM) to tensor(BIAS, BgeM3Encoder.DIM)
            }

        /** The entries of the weight and of the bias in the archive. */
        private const val WEIGHT = "/data/0"
        private const val BIAS = "/data/1"
    }
}
