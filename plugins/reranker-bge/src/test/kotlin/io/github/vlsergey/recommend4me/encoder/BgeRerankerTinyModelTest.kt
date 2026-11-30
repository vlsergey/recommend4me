package io.github.vlsergey.recommend4me.encoder

import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.TinyModels
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals

/**
 * The reranker's own work on a model of a few words whose number of a pair is how many pieces it was read as
 * ([TinyModels.pieceCountGraph]), in every build: what the real model's tests check only where its files are. A pair of
 * two texts is `<s> first </s></s> second </s>`, each text cut to half the reach; a line searched for takes what it
 * needs, the text what it leaves; the pairs, sorted by length into batches, given back in their own order.
 */
class BgeRerankerTinyModelTest {
    private val reranker =
        Files.createTempDirectory("reranker-tiny").let { dir ->
            TinyModels.tokenizer(dir.resolve(BgeReranker.TOKENIZER), WORDS)
            TinyModels.pieceCountGraph(dir.resolve(BgeReranker.MODEL))
            BgeReranker(Onnx(dir))
        }

    @Test
    fun `two texts of a pair are read whole when short and cut each to half the reach when long`() {
        val long = "the hero walks on . ".repeat(LONG)
        val scores = reranker.score(listOf("dragon sleeps" to "the hill", long to long, "dragon sleeps" to long))
        assertContentEquals(
            floatArrayOf(2f + 2 + SPECIAL, BgeReranker.REACH.toFloat(), 2f + SIDE + SPECIAL),
            scores,
        )
    }

    @Test
    fun `a line searched for takes what it needs, every text what the line leaves of the reach`() {
        val long = "the hero walks on . ".repeat(LONG)
        assertContentEquals(
            floatArrayOf(BgeReranker.REACH.toFloat(), 1f + 2 + SPECIAL, 1f + 1 + SPECIAL),
            reranker.rank("dragon", listOf(long, "the hill", "hero")),
        )
    }

    private companion object {
        val WORDS = listOf("dragon", "sleeps", "the", "hill", "hero", "walks", "on", ".")
        const val LONG = 200
        const val SPECIAL = 4
        const val SIDE = (BgeReranker.REACH - SPECIAL) / 2
    }
}
