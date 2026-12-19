package io.github.vlsergey.recommend4me.matrix

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The two-column example of P. Uznański, "Thin Matrix Multiplication in O(N²) Time", section 2.
 * https://github.com/izulin/thinmatmul/blob/main/main.tex
 *
 * Both inputs are row-major, as in ItemProducts.coordinates. A column of the right operand occupies a row of [vectors].
 * All entries are exactly representable in BF16.
 */
internal class ThinProduct(val m: Int, val k: Int, val n: Int) {
    private val random = Random(42)
    val matrix = FloatArray(m * k) { number() }
    // Adjacent columns can have very different scales. Deliberately include zero in the tail test.
    val vectors = FloatArray(n * k) { if (it / k % 2 == 0) number() / RATIO else number() }

    private fun number() = Math.scalb(random.nextInt(-MAX, MAX + 1).toFloat(), random.nextInt(-13, -7))

    /** Columns 1 and 2 are nearly opposite. The third is empty and the last has no partner. */
    fun cancellationCase() {
        for (i in 0 until k) vectors[k + i] = -vectors[i]
        vectors[k] = Math.scalb(vectors[k], -1)
        vectors.fill(0f, 2 * k, 3 * k)
    }

    fun direct() =
        FloatArray(m * n) { at ->
            val row = at / n * k
            val col = at % n * k
            var dot = 0.0
            for (i in 0 until k) dot += matrix[row + i].toDouble() * vectors[col + i]
            dot.toFloat()
        }

    // Each Int holds two BF16 entries in the little-endian order of the card.
    fun pack(input: FloatArray) =
        IntArray((input.size + 1) / 2) { i ->
            val first = input[2 * i].toRawBits()
            val next = if (2 * i + 1 < input.size) input[2 * i + 1].toRawBits() else 0
            (first ushr Short.SIZE_BITS) or (next and HIGH)
        }

    /** Worst column's relative L2 error, or absolute L2 for a zero column. */
    fun relativeError(expected: FloatArray, actual: FloatArray): Double {
        val signal = DoubleArray(n)
        val noise = DoubleArray(n)
        for (i in expected.indices) {
            val value = expected[i].toDouble()
            val delta = value - actual[i]
            signal[i % n] += value * value
            noise[i % n] += delta * delta
        }
        return signal.indices.maxOf { j ->
            if (signal[j] == 0.0) sqrt(noise[j]) else sqrt(noise[j] / signal[j])
        }
    }

    private companion object {
        const val MAX = 255
        const val RATIO = 1024f
        const val HIGH = -65536
    }
}

class TwoColumnsTest {
    @Test
    fun `paired columns agree with independent dots through partial rows, strips and an odd final column`() {
        for (size in listOf(1, 2, 31, 32, 33, 64, 65, 131)) {
            val product = ThinProduct(size, size, 5)
            product.cancellationCase()
            val error = product.relativeError(product.direct(), paired(product))
            assertTrue(error < 1e-5, "worst column at size $size has error $error")
        }
    }

    @Test
    fun `adjacent columns three orders of magnitude apart retain the smaller signal`() {
        val product = ThinProduct(80, 1024, 2)
        val error = product.relativeError(product.direct(), paired(product))
        assertTrue(error < 1e-5, "worst column has error $error")
    }

    @Test
    fun `BF16 inputs keep both lanes and the last unpaired value`() {
        val product = ThinProduct(3, 7, 5)
        val packed = product.pack(product.vectors)
        for ((i, expected) in product.vectors.withIndex()) {
            val bits = packed[i / 2] ushr (i % 2 * Short.SIZE_BITS)
            assertEquals(expected, Float.fromBits(bits shl Short.SIZE_BITS))
        }
    }

    private fun paired(problem: ThinProduct): FloatArray =
        with(problem) {
            val out = FloatArray(m * n)
            for (col in 0 until n step 2) {
                pair(col, out)
            }
            out
        }

    private fun ThinProduct.pair(col: Int, out: FloatArray) {
        val sx = scale(col)
        val sy = scale(col + 1)
        for (row in 0 until m step SIDE) {
            for (base in 0 until k step 2 * SIDE) {
                val panel = strip(row, base, col, sx, sy)
                for (i in 0 until minOf(m - row, SIDE)) {
                    val at = (row + i) * n + col
                    out[at] += panel.first[i] * sx
                    if (col + 1 < n) out[at + 1] += panel.second[i] * sy
                }
            }
        }
    }

    private fun ThinProduct.scale(col: Int): Float {
        if (col >= n) return 0f
        val peak = (0 until k).maxOf { abs(vectors[col * k + it]) }
        return if (peak == 0f) 0f else Math.scalb(1f, Math.getExponent(peak))
    }

    private fun ThinProduct.strip(row: Int, base: Int, col: Int, sx: Float, sy: Float): Pair<FloatArray, FloatArray> {
        fun entry(i: Int, j: Int) = if (row + i < m && base + j < k) matrix[(row + i) * k + base + j] else 0f
        fun column(c: Int, offset: Int, scale: Float) =
            FloatArray(SIDE) { j ->
                if (scale == 0f || base + offset + j >= k) 0f else vectors[c * k + base + offset + j] / scale
            }
        val x = column(col, 0, sx)
        val u = column(col, SIDE, sx)
        val y = column(col + 1, 0, sy)
        val v = column(col + 1, SIDE, sy)
        val (ax, atv) = both(x, v) { i, j -> entry(i, j) }
        val (bty, bu) = both(y, u) { i, j -> entry(j, SIDE + i) }
        val (left, right) = both(y, v) { i, j -> entry(i, j) + entry(j, SIDE + i) }
        return FloatArray(SIDE) { ax[it] + bu[it] } to FloatArray(SIDE) { (left[it] - bty[it]) + (right[it] - atv[it]) }
    }

    /** M a and Mᵀ b share each product. Subtract the extra terms after both sums. */
    private fun both(a: FloatArray, b: FloatArray, matrix: (Int, Int) -> Float): Pair<FloatArray, FloatArray> {
        val rows = FloatArray(SIDE)
        val cols = FloatArray(SIDE)
        val rowSums = FloatArray(SIDE)
        val colSums = FloatArray(SIDE)
        for (i in rows.indices) {
            for (j in cols.indices) {
                val value = matrix(i, j)
                val p = value * (a[j] + b[i])
                rows[i] += p
                cols[j] += p
                rowSums[i] += value
                colSums[j] += value
            }
        }
        for (i in rows.indices) {
            rows[i] -= rowSums[i] * b[i]
            cols[i] -= colSums[i] * a[i]
        }
        return rows to cols
    }

    private companion object {
        const val SIDE = 32
    }
}
