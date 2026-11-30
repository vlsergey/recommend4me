package io.github.vlsergey.recommend4me.encoder

import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.PluginStart
import io.github.vlsergey.recommend4me.onnx.TinyModels
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The encoder's own work on a model of its own ([TinyModels.patchGraph]) and a positional grid of numbers of its own,
 * in every build: what the real model's test checks only where its export is. A picture cut into patches of its
 * proportions, the grid resized to them; a picture of a batch given the vector it has alone, whatever the others' sizes
 * and padding, in its own place; every vector of unit length.
 */
class Siglip2TinyModelTest {
    private val dir =
        Files.createTempDirectory("siglip2-tiny").also { dir ->
            TinyModels.patchGraph(dir.resolve(Siglip2Encoder.MODEL), PATCH_VALUES, Siglip2Encoder.DIM)
            positions(dir.resolve(Siglip2Encoder.POSITIONS))
        }
    private val siglip = Siglip2Encoder(Onnx(dir))

    private fun cos(a: FloatArray, b: FloatArray) = a.indices.sumOf { (a[it] * b[it]).toDouble() }

    @Test
    fun `a picture of a batch has the vector it has alone, in its own place, of unit length`() {
        val wide = siglip.prepare(picture(1600, 400, 1))
        val tall = siglip.prepare(picture(300, 900, 2))
        val small = siglip.prepare(picture(40, 30, 3))
        assertEquals(Siglip2Encoder.sizeFor(400, 1600), wide.rows * PATCH to wide.cols * PATCH)
        val together = siglip.encode(listOf(wide, tall, small))
        val alone = listOf(wide, tall, small).map { siglip.encode(listOf(it)).single() }
        together.zip(alone).forEach { (t, a) ->
            assertEquals(1.0, cos(t, t), CLOSE)
            assertEquals(1.0, cos(t, a), CLOSE)
        }
        assertTrue(cos(together[0], together[1]) < 1 - CLOSE, "two pictures, two vectors")
    }

    @Test
    fun `started as the application starts it, the plugin is this encoder, ready of its files`() {
        PluginStart.of(dir).use { context ->
            val started = context.getBean(ImageEncoder::class.java)
            assertTrue(started.ready())
            assertEquals(Siglip2Encoder.ENCODER, started.id)
            val vector = started.encode(listOf(started.prepare(picture(300, 200, 1)))).single()
            assertEquals(started.dim, vector.size)
            assertEquals(1.0, cos(vector, siglip.encode(listOf(siglip.prepare(picture(300, 200, 1)))).single()), CLOSE)
        }
        PluginStart.of(Files.createTempDirectory("siglip2-none")).use { context ->
            assertFalse(context.getBean(ImageEncoder::class.java).ready(), "of no files, not ready")
        }
    }

    private companion object {
        const val PATCH = Siglip2Encoder.PATCH
        const val PATCH_VALUES = PATCH * PATCH * 3
        const val GRID = 16
        const val CLOSE = 1e-4

        /** A picture of [w]×[h] of a pattern of its own [seed]. */
        fun picture(w: Int, h: Int, seed: Int): BufferedImage =
            BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also { image ->
                for (y in 0 until h) for (x in 0 until w) {
                    val v = ((sin(x * 0.05 * seed + y * 0.03) + 1) * 127).toInt()
                    image.setRGB(x, y, (v shl 16) or ((255 - v) shl 8) or (x * seed % 256))
                }
            }

        /** The positional grid as the export keeps it: (y·16 + x, d) of floats, numbers of its own. */
        fun positions(path: Path) {
            val dim = Siglip2Encoder.DIM
            val buffer = ByteBuffer.allocate(GRID * GRID * dim * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            repeat(GRID * GRID * dim) { buffer.putFloat(sin(it * 0.011).toFloat()) }
            Files.write(path, buffer.array())
        }
    }
}
