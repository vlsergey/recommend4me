package io.github.vlsergey.recommend4me.fulltext

import java.util.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * The full-text vectors of the windows as they are kept and read: every window's characters read back, a bit a number
 * after the rotation; the line's own window the first by its score, and the scores in the order of the cosines of
 * windows near and far; the windows of two centres scored as their closeness to the line, one measure of both; a value
 * of another format, or cut short, not read.
 */
class FullTextVectorsTest {
    private val draw = Random(5)

    private fun unit(v: FloatArray): FloatArray {
        val n = kotlin.math.sqrt(v.sumOf { it.toDouble() * it }).toFloat()
        return FloatArray(v.size) { v[it] / n }
    }

    private fun gaussian(n: Int) = FloatArray(n) { draw.nextGaussian().toFloat() }

    @Test
    fun `a vector is turned as the rotation's rows multiply it, within the last digits`() {
        listOf(100, 1024).forEach { dim ->
            val centre = FullTextCentre("c", gaussian(dim), 1f)
            val v = unit(gaussian(dim))
            val got = centre.turned(v)
            FullTextRotation.of(dim).forEachIndexed { k, row ->
                val want = row.indices.sumOf { row[it].toDouble() * (v[it] - centre.centre!![it]) }
                assertEquals(want, got[k].toDouble(), 1e-4, "$dim numbers, row $k")
            }
        }
    }

    @Test
    fun `the windows read back, the nearer to the line the higher`() {
        val dim = 100
        val centre = FullTextCentre("c", FloatArray(dim) { 0.05f * draw.nextGaussian().toFloat() }, 1f)
        val line = unit(gaussian(dim))
        // The line's own vector, one near it, one farther, one apart
        val near = unit(FloatArray(dim) { line[it] + 0.5f * draw.nextGaussian().toFloat() / 10 })
        val farther = unit(FloatArray(dim) { line[it] + 2f * draw.nextGaussian().toFloat() / 10 })
        val apart = unit(gaussian(dim))
        val windows = listOf(line, near, farther, apart).mapIndexed { k, v -> TextWindow(k * 10, k * 10 + 7, v) }
        val packed = FullTextVectors.pack(windows, centre)
        assertEquals(
            FullTextVectors.HEAD + 4 * (FullTextVectors.WINDOW_HEAD + 2 * Long.SIZE_BYTES),
            packed.size,
            "two words of 100 bits",
        )

        val query = FullTextVectors.query(line, centre)
        assertTrue(FullTextVectors.readable(packed, query), "of the query's format")
        // Of the format before, a byte of signs a number: 13 bytes a window of 100 numbers, not words of 64 bits
        val before = java.nio.ByteBuffer.allocate(FullTextVectors.HEAD + 4 * (FullTextVectors.WINDOW_HEAD + 13))
        before.putInt(13).putInt(4)
        assertFalse(FullTextVectors.readable(before.array(), query), "of the format before")
        assertFalse(FullTextVectors.readable(packed.copyOf(packed.size - 1), query), "cut short")
        val read = ArrayList<Triple<Int, Int, Float>>()
        FullTextVectors.forEachWindow(packed) { from, to, at -> read += Triple(from, to, query.score(packed, at)) }
        assertEquals(listOf(0 to 7, 10 to 17, 20 to 27, 30 to 37), read.map { it.first to it.second })
        val scores = read.map { it.third }
        assertTrue(scores == scores.sortedDescending(), "$scores")
    }

    @Test
    fun `the windows of two centres scored as their closeness to the line, within what the bits blur`() {
        val dim = 1024
        val line = unit(gaussian(dim))
        // Two sites' windows: a common part of each its own, as a site's chapters and its texts are, and some near the
        // line
        val errors =
            listOf(0.7f, 0.6f)
                .mapIndexed { s, length ->
                    val common = unit(gaussian(dim)).map { it * length }.toFloatArray()
                    val windows =
                        List(200) { k ->
                            val near = if (k % 4 == 0) 0.5f else 0f
                            unit(
                                FloatArray(dim) {
                                    common[it] + near * line[it] + 0.7f * draw.nextGaussian().toFloat() / 32
                                }
                            )
                        }
                    val mean = FloatArray(dim) { i -> windows.map { it[i] }.average().toFloat() }
                    val spread =
                        kotlin.math
                            .sqrt(
                                windows
                                    .map { w ->
                                        w.indices.sumOf { ((w[it] - mean[it]) * (w[it] - mean[it])).toDouble() }
                                    }
                                    .average()
                            )
                            .toFloat()
                    val centre = FullTextCentre("s$s", mean, spread)
                    val packed = FullTextVectors.pack(windows.mapIndexed { k, v -> TextWindow(k, k + 1, v) }, centre)
                    val query = FullTextVectors.query(line, centre)
                    val scores = ArrayList<Float>()
                    FullTextVectors.forEachWindow(packed) { _, _, at -> scores += query.score(packed, at) }
                    windows.mapIndexed { k, w ->
                        kotlin.math.abs(scores[k] - w.indices.sumOf { (w[it] * line[it]).toDouble() }.toFloat())
                    }
                }
                .flatten()
        assertTrue(errors.average() < 0.05, "the mean error of the closeness ${errors.average()}")
    }
}
