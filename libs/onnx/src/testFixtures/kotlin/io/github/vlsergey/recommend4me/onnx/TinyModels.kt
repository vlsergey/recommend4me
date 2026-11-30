package io.github.vlsergey.recommend4me.onnx

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sin

/**
 * MODELS SMALL ENOUGH FOR EVERY BUILD'S TESTS (owner, 2026-11-30: "small models for the tests"): a plugin's code around
 * its graph — its tokenizer read, its texts cut into windows, its batches, its pooling, its vectors made of unit length
 * — run where the real model's files are not, of a vocabulary of a few words and a graph of a table of their vectors.
 * What they compute means nothing; that the plugin reads them as it reads its real model is what is tested. Written
 * under the names the plugin opens its files by, into a folder of the test's own.
 */
object TinyModels {
    /** The special pieces of XLM-RoBERTa, in its order: what multilingual-e5 and bge-m3 open and close windows by. */
    val XLM_ROBERTA = listOf("<s>", "<pad>", "</s>", "<unk>")

    /**
     * A tokenizer of the format of Hugging Face's `tokenizers` (tokenizer.json) at [path]: the [special] pieces first,
     * then every word of [words] a piece of its own, in lower case, split at the spaces and the signs; a text opened by
     * [bos] and closed by [eos] when special pieces are asked for, a word of none [unk]. The ids: the pieces' places.
     * How many pieces it has: the rows of the table of a graph of it ([textGraph]).
     */
    fun tokenizer(
        path: Path,
        words: List<String>,
        special: List<String> = XLM_ROBERTA,
        bos: String = special[0],
        eos: String = special[2],
        unk: String = special[3],
    ): Int {
        val pieces = special + words.map { it.lowercase() }.distinct().filter { it !in special }
        val id = pieces.withIndex().associate { (i, p) -> p to i }
        fun token(p: String) = """{"SpecialToken": {"id": ${quoted(p)}, "type_id": 0}}"""
        val added =
            special.joinToString(",\n    ") { p ->
                """{"id": ${id.getValue(p)}, "content": ${quoted(p)}, "single_word": false, "lstrip": false, """ +
                    """"rstrip": false, "normalized": false, "special": true}"""
            }
        val vocabulary = pieces.joinToString(", ") { "${quoted(it)}: ${id.getValue(it)}" }
        val sequence = """{"Sequence": {"id": "A", "type_id": 0}}"""
        val specials =
            listOf(bos, eos).distinct().joinToString(", ") { p ->
                """${quoted(p)}: {"id": ${quoted(p)}, "ids": [${id.getValue(p)}], "tokens": [${quoted(p)}]}"""
            }
        Files.writeString(
            path,
            """
            {
              "version": "1.0",
              "truncation": null,
              "padding": null,
              "added_tokens": [
                $added
              ],
              "normalizer": {"type": "Lowercase"},
              "pre_tokenizer": {"type": "Whitespace"},
              "post_processor": {
                "type": "TemplateProcessing",
                "single": [${token(bos)}, $sequence, ${token(eos)}],
                "pair": [${token(bos)}, $sequence, ${token(eos)}, {"Sequence": {"id": "B", "type_id": 0}}, ${token(eos)}],
                "special_tokens": {$specials}
              },
              "decoder": null,
              "model": {"type": "WordLevel", "vocab": {$vocabulary}, "unk_token": ${quoted(unk)}}
            }
            """
                .trimIndent(),
        )
        return pieces.size
    }

    /**
     * A text encoder's graph at [path]: of `input_ids` and `attention_mask` of [batch, pieces] — and the [extra] inputs
     * of the same shape, read by nothing, as a graph of BERT reads its `token_type_ids` — every piece's vector of
     * [width] numbers of a table of [vocabulary] rows with the largest of its text's rows, number by number, added, as
     * attention gives every piece something of the rest — the first piece of another text another, of a part of a text
     * another than of the whole —, nought where the mask is: [output] of [batch, pieces, width], as a transformer's
     * last hidden state.
     */
    fun textGraph(
        path: Path,
        vocabulary: Int,
        width: Int,
        output: String = "last_hidden_state",
        extra: List<String> = emptyList(),
    ) {
        val graph =
            OnnxGraph("tiny")
                .input(IDS, OnnxGraph.INT64, BATCH, PIECES)
                .input(MASK, OnnxGraph.INT64, BATCH, PIECES)
                .output(output, OnnxGraph.FLOAT, BATCH, PIECES, width.toLong())
                .constant(TABLE, table(vocabulary, width), OnnxGraph.FLOAT, vocabulary.toLong(), width.toLong())
                .constant(LAST_AXIS, longArrayOf(2), 1)
                .constant(ONE, floatArrayOf(1f), OnnxGraph.FLOAT, 1)
                .node("Gather", listOf(TABLE, IDS), listOf(EMBEDDED), mapOf("axis" to 0))
                .node("Cast", listOf(MASK), listOf(MASK_FLOAT), mapOf("to" to OnnxGraph.FLOAT))
                .node("Unsqueeze", listOf(MASK_FLOAT, LAST_AXIS), listOf(MASK_ROWS))
                .node("Mul", listOf(EMBEDDED, MASK_ROWS), listOf(MASKED))
                // The padding of a shorter text of the batch far below any row: the largest is of its own pieces
                .constant(FAR_BELOW, floatArrayOf(PADDING_BELOW), OnnxGraph.FLOAT, 1)
                .node("Sub", listOf(MASK_ROWS, ONE), listOf(PADDING))
                .node("Mul", listOf(PADDING, FAR_BELOW), listOf(PADDING_FAR))
                .node("Add", listOf(MASKED, PADDING_FAR), listOf(UNPADDED))
                .node("ReduceMax", listOf(UNPADDED), listOf(LARGEST), mapOf("axes" to longArrayOf(1), "keepdims" to 1))
                .node("Mul", listOf(LARGEST, MASK_ROWS), listOf(LARGEST_ROWS))
                .node("Add", listOf(MASKED, LARGEST_ROWS), listOf(output))
        extra.forEach { graph.input(it, OnnxGraph.INT64, BATCH, PIECES) }
        Files.write(path, graph.bytes(OPSET))
    }

    /**
     * A cross-encoder's graph at [path]: of `input_ids` and `attention_mask` of [batch, pieces] one number of a row,
     * [output] of [batch, 1] — how many pieces of it are real, as the mask says: what a pair was read as, the pieces of
     * its texts cut or not, told by the number it is given.
     */
    fun pieceCountGraph(path: Path, output: String = "logits") {
        val graph =
            OnnxGraph("tiny-pairs")
                .input(IDS, OnnxGraph.INT64, BATCH, PIECES)
                .input(MASK, OnnxGraph.INT64, BATCH, PIECES)
                .output(output, OnnxGraph.FLOAT, BATCH, 1)
                .constant(PIECES_AXIS, longArrayOf(1), 1)
                .node("Cast", listOf(MASK), listOf(MASK_FLOAT), mapOf("to" to OnnxGraph.FLOAT))
                .node("ReduceSum", listOf(MASK_FLOAT, PIECES_AXIS), listOf(output), mapOf("keepdims" to 1))
        Files.write(path, graph.bytes(OPSET))
    }

    /**
     * A picture encoder's graph at [path], as SigLIP 2 NaFlex is fed: `patches` of [batch, patches, [values]],
     * `positions` of [batch, patches, [width]] and `mask` of [batch, patches]; every patch multiplied by a matrix of
     * its own, its position added, the mean over the real patches of a picture: [output] of [batch, width]. A picture
     * of a batch is given the same vector as alone, whatever the padding of the others.
     */
    fun patchGraph(path: Path, values: Int, width: Int, output: String = "embeddings") {
        val graph =
            OnnxGraph("tiny-pictures")
                .input(PATCHES, OnnxGraph.FLOAT, BATCH, PIECES, values.toLong())
                .input(POSITIONS, OnnxGraph.FLOAT, BATCH, PIECES, width.toLong())
                .input(PATCH_MASK, OnnxGraph.INT64, BATCH, PIECES)
                .output(output, OnnxGraph.FLOAT, BATCH, width.toLong())
                .constant(TABLE, table(values, width), OnnxGraph.FLOAT, values.toLong(), width.toLong())
                .constant(LAST_AXIS, longArrayOf(2), 1)
                .constant(PIECES_AXIS, longArrayOf(1), 1)
                .node("MatMul", listOf(PATCHES, TABLE), listOf(EMBEDDED))
                .node("Add", listOf(EMBEDDED, POSITIONS), listOf(PLACED))
                .node("Cast", listOf(PATCH_MASK), listOf(MASK_FLOAT), mapOf("to" to OnnxGraph.FLOAT))
                .node("Unsqueeze", listOf(MASK_FLOAT, LAST_AXIS), listOf(MASK_ROWS))
                .node("Mul", listOf(PLACED, MASK_ROWS), listOf(MASKED))
                .node("ReduceSum", listOf(MASKED, PIECES_AXIS), listOf(SUM), mapOf("keepdims" to 0))
                .node("ReduceSum", listOf(MASK_FLOAT, PIECES_AXIS), listOf(COUNT), mapOf("keepdims" to 1))
                .node("Div", listOf(SUM, COUNT), listOf(output))
        Files.write(path, graph.bytes(OPSET))
    }

    /** Every row of [rows] a vector of its own of [width] numbers, the same in every run. */
    private fun table(rows: Int, width: Int): FloatArray =
        FloatArray(rows * width) { i -> sin(i * GOLDEN + (i / width) * PHASE).toFloat() }

    private fun quoted(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private const val IDS = "input_ids"
    private const val MASK = "attention_mask"
    private const val TABLE = "table"
    private const val LAST_AXIS = "last_axis"
    private const val EMBEDDED = "embedded"
    private const val MASK_FLOAT = "mask_float"
    private const val MASK_ROWS = "mask_rows"
    private const val MASKED = "masked"
    private const val ONE = "one"
    private const val FAR_BELOW = "far_below"
    private const val PADDING = "padding"
    private const val PADDING_FAR = "padding_far"
    private const val UNPADDED = "unpadded"
    private const val PADDING_BELOW = 1e4f
    private const val LARGEST = "largest"
    private const val LARGEST_ROWS = "largest_rows"
    private const val PIECES_AXIS = "pieces_axis"
    private const val PATCHES = "patches"
    private const val POSITIONS = "positions"
    private const val PATCH_MASK = "mask"
    private const val PLACED = "placed"
    private const val SUM = "sum"
    private const val COUNT = "count"
    private const val BATCH = "batch"
    private const val PIECES = "pieces"
    private const val OPSET = 17
    private const val GOLDEN = 0.618034
    private const val PHASE = 1.7
}
