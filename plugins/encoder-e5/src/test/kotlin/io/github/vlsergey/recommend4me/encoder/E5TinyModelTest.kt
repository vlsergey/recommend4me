package io.github.vlsergey.recommend4me.encoder

import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.PluginStart
import io.github.vlsergey.recommend4me.onnx.TinyModels
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The encoder's own work on a model of a few words ([TinyModels]), in every build: what the real model's tests check
 * only where its files are. A text cut into windows of [E5Encoder.WINDOW] pieces, prefix and special pieces included,
 * each one's vector the mean of its pieces' rows, the text's their mean by length, every vector of unit length; the
 * windows' places in the text; a query and a passage of the same words told apart by their prefixes.
 */
class E5TinyModelTest {
    private val dir = Files.createTempDirectory("e5-tiny")
    private val encoder =
        E5Encoder(Onnx(dir)).also {
            val pieces = TinyModels.tokenizer(dir.resolve(E5Encoder.TOKENIZER), WORDS)
            TinyModels.textGraph(dir.resolve(E5Encoder.MODEL), pieces, E5Encoder.DIM)
        }

    private fun cos(a: FloatArray, b: FloatArray) = a.indices.sumOf { (a[it] * b[it]).toDouble() }

    @Test
    fun `a long text is read in windows, every vector of unit length, an empty text of none`() {
        assertTrue(encoder.ready())
        val long = "A game about a photographer in a big city. ".repeat(LONG)
        assertTrue(encoder.pieces(long).size > E5Encoder.WINDOW, "longer than one window")
        val (v, empty, blank) = encoder.encode(listOf(long, "", "   "))
        assertEquals(E5Encoder.DIM, v!!.size)
        assertEquals(1.0, cos(v, v), CLOSE)
        assertNull(empty)
        assertNull(blank)

        val (windows, none) = encoder.encodeWindows(listOf(long, ""))
        val spans = encoder.windowSpans(long)
        assertTrue(windows.size > 1)
        assertEquals(windows.size, spans.size)
        windows.forEach { assertEquals(1.0, cos(it, it), CLOSE) }
        assertTrue(none.isEmpty())
        // The windows follow one another through the text, from its first word to its last
        assertEquals(0, spans.first().first)
        assertEquals(long.trimEnd().length, spans.last().last + 1)
        spans.zipWithNext().forEach { (a, b) -> assertTrue(a.last < b.first) }
    }

    @Test
    fun `a text gives the same vector every time, another text another, a query another than a passage`() {
        val (dragons, again, college) =
            encoder.encode(listOf("Dragons and knights", "Dragons and knights", "College and lectures"))
        assertContentEquals(dragons, again)
        assertTrue(cos(dragons!!, college!!) < 1 - CLOSE)
        val query = encoder.encode(listOf("Dragons and knights"), TextKind.QUERY).single()!!
        assertTrue(cos(dragons, query) < 1 - CLOSE)
    }

    @Test
    fun `started as the application starts it, the plugin is this encoder, ready of its files, of no pieces`() {
        PluginStart.of(dir).use { context ->
            val started = context.getBean(TextEncoder::class.java)
            assertTrue(started.ready())
            assertEquals(E5Encoder.ENCODER, started.id)
            // Its windows are named by the encoder alone: it cuts a text one way
            assertEquals(started.id, started.windowsId)
            assertNull(started.pieces)
            val text = listOf("Dragons and knights")
            assertContentEquals(encoder.encode(text).single(), started.encode(text).single())
            assertEquals(started.dim, started.encode(text).single()!!.size)
        }
        PluginStart.of(Files.createTempDirectory("e5-none")).use { context ->
            assertFalse(context.getBean(TextEncoder::class.java).ready(), "of no files, not ready")
        }
    }

    private companion object {
        val WORDS =
            listOf("query", "passage", ":", "a", "game", "about", "photographer", "in", "big", "city", ".") +
                listOf("dragons", "and", "knights", "college", "lectures")
        const val LONG = 80
        const val CLOSE = 1e-4
    }
}
