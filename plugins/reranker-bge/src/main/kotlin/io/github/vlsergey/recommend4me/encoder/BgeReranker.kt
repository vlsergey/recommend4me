package io.github.vlsergey.recommend4me.encoder

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import io.github.vlsergey.recommend4me.onnx.Batching
import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.OnnxModel
import io.github.vlsergey.recommend4me.onnx.RunMemory
import io.github.vlsergey.recommend4me.onnx.floats
import java.nio.LongBuffer
import java.nio.file.Files
import java.util.stream.IntStream

/**
 * A MULTILINGUAL CROSS-ENCODER: BAAI/bge-reranker-v2-m3 (XLM-RoBERTa large, Apache-2.0) as an ONNX graph in half
 * precision. The two texts go in as one sequence, `<s> first </s></s> second </s>`, and the graph answers one number,
 * the logit of the second answering the first.
 *
 * Each text of a pair of two texts of works is cut to [SIDE] tokens: a description of a work says what it is in its
 * first lines, and attention costs the square of the length. A line searched for against texts ([rank]) is short: the
 * text takes what it leaves of the [REACH]. The texts are cut once ([prepare]), on every core, however many pairs each
 * is in: cut on the card's turn, they kept it waiting. Pairs are SORTED BY LENGTH before batching, as the text
 * encoder's windows are: a batch is padded to its longest pair, as large as the card's free memory lets ([BATCHING]).
 */
class BgeReranker(private val onnx: Onnx) : TextReranker {

    private val tokenizer: HuggingFaceTokenizer by lazy {
        val p = onnx.path(TOKENIZER)
        check(Files.isRegularFile(p)) { "The reranker's tokenizer is missing: ${p.toAbsolutePath()}" }
        HuggingFaceTokenizer.newInstance(
            p,
            mapOf("addSpecialTokens" to "false", "truncation" to "false", "padding" to "false"),
        )
    }

    /** The ids that open and close a text: <s> and </s> of XLM-RoBERTa. */
    private val bos: Long by lazy { tokenizer.encode("", true, false).ids.first() }
    private val eos: Long by lazy { tokenizer.encode("", true, false).ids.last() }

    override val id = RERANKER

    override fun ready(): Boolean = onnx.has(MODEL) && onnx.has(TOKENIZER)

    /**
     * The pieces of every text, cut to what the reranker reads of one text at most: its reach less the four special
     * pieces.
     */
    private class Pieces(val of: Array<LongArray>) : PreparedTexts {
        override val size
            get() = of.size
    }

    override fun prepare(texts: List<String>): PreparedTexts {
        val out = arrayOfNulls<LongArray>(texts.size)
        // An equal share of the texts for every core, each share cut in one call
        val cores = Runtime.getRuntime().availableProcessors()
        val share = (texts.size + cores - 1) / cores
        IntStream.range(0, cores).parallel().forEach { k ->
            val from = k * share
            val to = minOf(texts.size, from + share)
            if (from >= to) return@forEach
            tokenizer.batchEncode(texts.subList(from, to), false, false).forEachIndexed { i, e ->
                out[from + i] = e.ids.let { if (it.size > TEXT) it.copyOf(TEXT) else it }
            }
        }
        return Pieces(Array(texts.size) { out[it]!! })
    }

    /**
     * Two texts of a work, each cut to [SIDE]: the pair is read as it always was, its kept scores stay the scores of
     * it.
     */
    override fun score(texts: PreparedTexts, first: IntArray, second: IntArray): FloatArray {
        val pieces = (texts as Pieces).of
        return read(first.indices.map { k -> pieces[first[k]].cut(SIDE) to pieces[second[k]].cut(SIDE) })
    }

    /** The line cut to [SIDE] at most, every text to what the line leaves of the reach. */
    override fun rank(query: String, texts: List<String>): FloatArray {
        val pieces = (prepare(listOf(query) + texts) as Pieces).of
        val line = pieces[0].cut(SIDE)
        return read(texts.indices.map { k -> line to pieces[k + 1].cut(TEXT - line.size) })
    }

    private fun LongArray.cut(n: Int) = if (size > n) copyOf(n) else this

    /** The logit of every pair, read in batches of pairs of a length alike. */
    private fun read(pairs: List<Pair<LongArray, LongArray>>): FloatArray {
        fun length(k: Int) = pairs[k].first.size + pairs[k].second.size + SPECIAL
        val out = FloatArray(pairs.size)
        val order = pairs.indices.sortedBy(::length)
        onnx.inBatches(GRAPH, order, ::length, BATCHING) { batch, graph ->
            val len = batch.maxOf(::length)
            val ids = LongArray(batch.size * len) { PAD }
            val mask = LongArray(batch.size * len)
            batch.forEachIndexed { r, k ->
                // <s> first </s></s> second </s>
                var at = r * len
                fun put(id: Long) {
                    ids[at] = id
                    mask[at] = 1
                    at++
                }
                put(bos)
                pairs[k].first.forEach(::put)
                put(eos)
                put(eos)
                pairs[k].second.forEach(::put)
                put(eos)
            }
            val shape = longArrayOf(batch.size.toLong(), len.toLong())
            val inputs =
                mutableMapOf(
                    "input_ids" to OnnxTensor.createTensor(onnx.env, LongBuffer.wrap(ids), shape),
                    "attention_mask" to OnnxTensor.createTensor(onnx.env, LongBuffer.wrap(mask), shape),
                )
            if (TOKEN_TYPES in graph.inputNames)
                inputs[TOKEN_TYPES] = OnnxTensor.createTensor(onnx.env, LongBuffer.wrap(LongArray(ids.size)), shape)
            val logits = graph.floats(inputs)
            batch.forEachIndexed { r, k -> out[k] = logits[r][0] }
        }
        return out
    }

    companion object {
        /** Kept with every score: scores of another reranker are made again. */
        const val RERANKER = "bge-reranker-v2-m3"
        const val MODEL = "bge-reranker-v2-m3-fp16.onnx"
        internal val GRAPH = OnnxModel(MODEL, 1_136_209_678L)
        const val TOKENIZER = "bge-reranker-v2-m3-tokenizer.json"
        private const val TOKEN_TYPES = "token_type_ids"
        private const val PAD = 1L

        /** The pieces read at once: the reach of XLM-RoBERTa's positions as the model was trained. */
        internal const val REACH = 512

        /** The special pieces of a pair: <s> first </s></s> second </s>. */
        private const val SPECIAL = 4

        /** What one text may take of the [REACH]: all of it but the four special pieces of a pair. */
        private const val TEXT = REACH - SPECIAL

        /** The tokens of each text of a pair of two texts: two of them and four special ones make at most [REACH]. */
        private const val SIDE = TEXT / 2

        /**
         * The batches of the pairs: of 64 on the card, as its free memory lets, of 8 on the processor. A run takes of
         * the card beyond the weights, measured of the graph (`BgeRerankerRunMemoryTest`), 2 GB of 64 pairs of 512
         * pieces: 68 bytes a pair of pieces of a row, 30 KB a piece.
         */
        internal val BATCHING =
            Batching(
                cardRows = 64,
                cpuRows = 8,
                page = REACH,
                memory = RunMemory(fixed = 32L shl 20, perPiece = 30L shl 10, perPair = 68),
            )
    }
}
