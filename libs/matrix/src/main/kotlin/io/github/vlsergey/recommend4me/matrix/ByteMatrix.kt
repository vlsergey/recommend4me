package io.github.vlsergey.recommend4me.matrix

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * ROWS OF A BYTE A NUMBER, each row with a scale of its own: a number is its byte (-127..127) times its row's scale,
 * the largest of the row 127 bytes (owner, 2026-11-20: the vectors of the texts the search of the duplicates holds, in
 * half the memory of half precision; 2026-11-23, the counts of the trigrams of the descriptions too). The scale keeps
 * the row's length: a unit row stays one, its cosine with itself 1 — of the largest made 127 alone, a short text whose
 * trigrams are counted 1 and 3 came out 0.984 of itself —, and a cosine of two unit rows moves by a few thousandths.
 * The bytes are off the heap, belonging to the garbage collector (`Arena.ofAuto`); the scales on it.
 */
class ByteMatrix
private constructor(
    override val rows: Int,
    override val cols: Int,
    private val seg: MemorySegment,
    private val scales: FloatArray,
    private val first: Int,
) : Rows {
    constructor(
        rows: Int,
        cols: Int,
    ) : this(rows, cols, Arena.ofAuto().allocate((rows.toLong() * cols).coerceAtLeast(1)), FloatArray(rows), 0)

    override fun rows(fromRow: Int, count: Int) =
        ByteMatrix(count, cols, slice(fromRow, count), scales, first + fromRow)

    /** Row [i] made of [v]'s [cols] numbers: of its largest, 127; of its length, its own. */
    fun put(i: Int, v: FloatArray) {
        val scale = scaleOf(v, cols)
        val at = i.toLong() * cols
        var length = 0.0
        var bytes = 0.0
        for (q in 0 until cols) {
            val b = byteOf(v[q], scale)
            seg.set(ValueLayout.JAVA_BYTE, at + q, b)
            length += v[q].toDouble() * v[q]
            bytes += b.toDouble() * b
        }
        scales[first + i] = if (bytes > 0.0) sqrt(length / bytes).toFloat() else 0f
    }

    override fun take(i: Int, into: FloatArray) {
        val scale = scales[first + i]
        val at = i.toLong() * cols
        for (q in 0 until cols) into[q] = seg.get(ValueLayout.JAVA_BYTE, at + q) * scale
    }

    /**
     * The product of the row [i] and the row [j] of [other]: of two rows of bytes, their bytes' products summed as
     * integers, times their scales — no row made single precision.
     */
    override fun dot(i: Int, other: Rows, j: Int): Float {
        if (other !is ByteMatrix) return super.dot(i, other, j)
        val p = i.toLong() * cols
        val q = j.toLong() * other.cols
        var sum = 0
        for (k in 0 until cols) {
            sum += seg.get(ValueLayout.JAVA_BYTE, p + k) * other.seg.get(ValueLayout.JAVA_BYTE, q + k)
        }
        return sum * scales[first + i] * other.scales[other.first + j]
    }

    override fun floats(fromRow: Int, count: Int, into: Floats) {
        IntStream.range(0, count).parallel().forEach { r ->
            val scale = scales[first + fromRow + r]
            val at = (fromRow + r).toLong() * cols
            val to = r * cols
            for (q in 0 until cols) into[to + q] = seg.get(ValueLayout.JAVA_BYTE, at + q) * scale
        }
    }

    /** The bytes of the rows [fromRow] to [fromRow] + [count]: what is sent to the card. */
    internal fun slice(fromRow: Int, count: Int): MemorySegment =
        seg.asSlice(fromRow.toLong() * cols, count.toLong() * cols)

    /** The scales of the rows [fromRow] to [fromRow] + [count]. */
    fun scales(fromRow: Int, count: Int): FloatArray = scales.copyOfRange(first + fromRow, first + fromRow + count)

    companion object {
        /** The byte of the largest number of a row. */
        private const val LARGEST = 127f

        private fun scaleOf(v: FloatArray, cols: Int): Float {
            var largest = 0f
            for (q in 0 until cols) largest = maxOf(largest, abs(v[q]))
            return if (largest > 0f) largest / LARGEST else 0f
        }

        private fun byteOf(x: Float, scale: Float): Byte = if (scale == 0f) 0 else (x / scale).roundToInt().toByte()
    }
}
