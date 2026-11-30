package io.github.vlsergey.recommend4me.encoder

import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.PluginStart
import io.github.vlsergey.recommend4me.onnx.TinyModels
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The reranker's own work on a model of a few words whose number of a pair is how many pieces it was read as
 * ([TinyModels.pieceCountGraph]), in every build: what the real model's tests check only where its files are. A pair of
 * two texts is `<s> first </s></s> second </s>`, each text cut to half the reach; a line searched for takes what it
 * needs, the text what it leaves; the pairs, sorted by length into batches, given back in their own order.
 */
class BgeRerankerTinyModelTest {
    private val dir =
        Files.createTempDirectory("reranker-tiny").also { dir ->
            TinyModels.tokenizer(dir.resolve(BgeReranker.TOKENIZER), WORDS)
            TinyModels.pieceCountGraph(dir.resolve(BgeReranker.MODEL))
        }
    private val reranker = BgeReranker(Onnx(dir))

    @Test
    fun `started as the application starts it, the plugin is this reranker, ready of its files`() {
        PluginStart.of(dir).use { context ->
            val started = context.getBean(TextReranker::class.java)
            assertTrue(started.ready())
            assertEquals(BgeReranker.RERANKER, started.id)
            val texts = started.prepare(listOf("dragon sleeps", "the hill", "hero"))
            assertEquals(3, texts.size)
            assertContentEquals(
                floatArrayOf(2f + 2 + SPECIAL, 2f + 1 + SPECIAL),
                started.score(texts, intArrayOf(0, 0), intArrayOf(1, 2)),
            )
        }
        PluginStart.of(Files.createTempDirectory("reranker-none")).use { context ->
            assertFalse(context.getBean(TextReranker::class.java).ready(), "of no files, not ready")
        }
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
