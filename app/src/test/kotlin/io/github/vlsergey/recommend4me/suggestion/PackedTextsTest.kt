package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.HalfMatrix
import io.github.vlsergey.recommend4me.vector.ByteVectors
import java.lang.foreign.ValueLayout
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.jupiter.api.Assumptions.assumeTrue

class PackedTextsTest {
    @Test
    fun `texts have the same rows with replacements, missing items and an old encoder`() {
        val texts = PackedTexts(4, 3)
        val first = floatArrayOf(0.5f, -1f, 0.25f)
        val last = floatArrayOf(-0.75f, 0.125f, 0f)
        texts.put(3, ByteVectors.pack(first))
        texts.put(1, ByteVectors.pack(first))
        texts.put(2, ByteVectors.pack(FloatArray(2)))
        texts.put(3, ByteVectors.pack(last))
        val block = texts.prepared("title").block(null)
        assertNull(block.card)
        assertContentEquals(intArrayOf(3, 1), block.rows)
        val expected = HalfMatrix(2, 3)
        listOf(last, first).forEachIndexed { i, v -> expected.putHalves(i, ByteVectors.halves(ByteVectors.pack(v))) }
        for (i in block.rows.indices) for (j in 0 until block.dim) assertEquals(expected[i, j], block.vectors[i, j])
    }

    @Test
    fun `a prepared portion has all its rows before the first walk and can be used again`() {
        val texts = PackedTexts(2, 3)
        val original = ByteVectors.pack(floatArrayOf(1f, 0f, -1f))
        texts.put(1, original)
        val picture = InputBlock("cover", HalfMatrix(1, 3), intArrayOf(0))
        val prepared = PreloadedInputs(listOf(texts.prepared("title")), listOf(picture), booleanArrayOf(false, true))
        original.fill(0)
        texts.put(1, ByteVectors.pack(FloatArray(3)))
        repeat(3) {
            prepared.prepare(null).use { inputs ->
                assertSame(prepared, inputs.preloaded)
                assertContentEquals(booleanArrayOf(false, true), inputs.encoded)
                assertSame(picture, inputs.blocks.last())
                val block = inputs.blocks.first()
                assertContentEquals(intArrayOf(-1, 0), block.slots(2))
                assertEquals(-1f, block.vectors[0, 2])
            }
        }
    }

    @Test
    fun `the card decodes the same half bytes even for odd strides and a partial last warp`() {
        val dir = Path.of(System.getProperty("recommend4me.local-data-dir") ?: "data", "cuda")
        assumeTrue(Files.exists(dir.resolve("nvrtc64_130_0.dll")), "no CUDA libraries with NVRTC")
        listOf("cudart64_13.dll", "cublasLt64_13.dll").forEach {
            System.load(dir.resolve(it).toAbsolutePath().toString())
        }
        val card = Cublas.open(dir)
        assumeTrue(card != null, "no card")
        val random = Random(42)
        for (dim in listOf(1, 257, 1024)) {
            val data =
                List(17) { i ->
                    ByteVectors.pack(FloatArray(dim) { if (i == 0) 0f else random.nextFloat() * 2 - 1 })
                }
            val texts = PackedTexts(data.size, dim)
            data.forEachIndexed(texts::put)
            val block = texts.prepared("title").block(card)
            assertNotNull(block.card).use { gpu ->
                val size = dim.toLong() * Short.SIZE_BYTES
                gpu.cublas.withMemory(0, 0) { memory ->
                    val host = memory.pinned(size * data.size)
                    gpu.vectors.download(host, host.bytes)
                    data.forEachIndexed { i, bytes ->
                        val actual = host.segment.asSlice(i * size, size).toArray(ValueLayout.JAVA_BYTE)
                        assertContentEquals(ByteVectors.halves(bytes), actual)
                        val expected = HalfMatrix(1, dim)
                        expected.putHalves(0, actual)
                        for (k in 0 until dim) assertEquals(expected[0, k], block.vectors[i, k])
                    }
                }
            }
            assertNull(block.card)
            assertEquals(dim, block.vectors.cols)
        }
    }
}
