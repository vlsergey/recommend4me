package io.github.vlsergey.recommend4me.encoder

import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.PluginStart
import io.github.vlsergey.recommend4me.onnx.TinyModels
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The encoder's own work ([BgeM3Mechanics]) on a model of a few words ([TinyModels]) and a ColBERT head of its own, in
 * every build: what the real model's tests check only where its files are.
 */
class BgeM3TinyModelTest : BgeM3Mechanics() {
    private val dir =
        Files.createTempDirectory("bge-m3-tiny").also { dir ->
            val pieces = TinyModels.tokenizer(dir.resolve(BgeM3Encoder.TOKENIZER), WORDS)
            TinyModels.textGraph(dir.resolve(BgeM3Encoder.MODEL), pieces, BgeM3Encoder.DIM)
            head(dir.resolve(BgeM3Pieces.HEAD))
        }
    override val onnx: Onnx = Onnx(dir)

    @Test
    fun `started as the application starts it, the plugin is this encoder, ready of its files, its pieces too`() {
        PluginStart.of(dir).use { context ->
            val started = context.getBean(TextEncoder::class.java)
            assertTrue(started.ready())
            assertEquals(BgeM3Encoder.ENCODER, started.id)
            // Its windows are named by the encoder and the way it cuts a text into scenes, its pieces by its head too
            assertTrue(started.windowsId.startsWith(started.id) && started.windowsId != started.id)
            val pieces = started.pieces!!
            assertTrue(pieces.ready())
            assertTrue(pieces.id.startsWith(started.id) && pieces.id != started.windowsId)
            assertEquals(started.dim, started.encode(listOf("дракон спит под холмом")).single()!!.size)
        }
        PluginStart.of(Files.createTempDirectory("bge-m3-none")).use { context ->
            val started = context.getBean(TextEncoder::class.java)
            assertFalse(started.ready(), "of no files, not ready")
            assertFalse(started.pieces!!.ready(), "of no files, no pieces")
        }
    }

    private companion object {
        val WORDS =
            listOf("глава", "герой", "идёт", "дальше", ":", ".", "шерлок", "холмс", "расследует", "загадочное") +
                listOf("убийство", "в", "лондоне", "дракон", "спит", "под", "холмом", "a", "dragon", "sleeps") +
                listOf("under", "the", "hill") +
                // The chapters' numbers of the long texts: every part of a text another than the rest
                (1..CHAPTERS).map(Int::toString)

        /**
         * A head as BAAI's file is — a PyTorch archive of the weight [out, in] and the bias, in half precision — of
         * numbers of its own, the same in every run.
         */
        fun head(path: Path) {
            val dim = BgeM3Encoder.DIM
            fun halves(count: Int, of: (Int) -> Double): ByteArray =
                ByteBuffer.allocate(count * Short.SIZE_BYTES)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .also { b -> repeat(count) { b.putShort(java.lang.Float.floatToFloat16(of(it).toFloat())) } }
                    .array()
            ZipOutputStream(Files.newOutputStream(path)).use { zip ->
                zip.putNextEntry(ZipEntry("colbert_linear/data/0"))
                zip.write(halves(dim * dim) { cos(it * WEIGHT_STEP) / dim })
                zip.putNextEntry(ZipEntry("colbert_linear/data/1"))
                zip.write(halves(dim) { cos(it * BIAS_STEP) / dim })
            }
        }

        const val CHAPTERS = 400
        const val WEIGHT_STEP = 0.37
        const val BIAS_STEP = 1.3
    }
}
