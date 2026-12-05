package io.github.vlsergey.recommend4me.vector

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A VECTOR KEPT A BYTE A NUMBER, of the vectors kept by millions — the texts' (owner, 2026-12-05: ficbook's 3.8 million
 * of them took 7.5 GB in half precision): its scale first, the largest of its numbers by size, float16 little-endian;
 * then every number of it a signed byte, of -127..127 of that scale. What it loses is of the last digits of a cosine, a
 * vector's own numbers half a step of its scale apart at most.
 */
object ByteVectors {

    fun pack(v: FloatArray): ByteArray {
        var scale = 0f
        for (x in v) scale = max(scale, abs(x))
        val out = ByteArray(Short.SIZE_BYTES + v.size)
        val half = java.lang.Float.floatToFloat16(scale).toInt()
        out[0] = half.toByte()
        out[1] = (half shr Byte.SIZE_BITS).toByte()
        // The scale as it is kept: the numbers made of the one they are read by
        val kept = java.lang.Float.float16ToFloat(half.toShort())
        if (kept > 0f) for (k in v.indices) out[Short.SIZE_BYTES + k] = (v[k] / kept * STEPS).roundToInt().toByte()
        return out
    }

    fun unpack(bytes: ByteArray): FloatArray {
        val step = scaleOf(bytes) / STEPS
        return FloatArray(bytes.size - Short.SIZE_BYTES) { bytes[Short.SIZE_BYTES + it] * step }
    }

    /** The vector in half precision, as [Vectors.half] keeps one: what the passes over the works lay out. */
    fun halves(bytes: ByteArray): ByteArray {
        val step = scaleOf(bytes) / STEPS
        val n = bytes.size - Short.SIZE_BYTES
        val out = ByteArray(n * Short.SIZE_BYTES)
        for (k in 0 until n) {
            val half = java.lang.Float.floatToFloat16(bytes[Short.SIZE_BYTES + k] * step).toInt()
            out[Short.SIZE_BYTES * k] = half.toByte()
            out[Short.SIZE_BYTES * k + 1] = (half shr Byte.SIZE_BITS).toByte()
        }
        return out
    }

    private fun scaleOf(bytes: ByteArray): Float =
        java.lang.Float.float16ToFloat(
            ((bytes[0].toInt() and UNSIGNED_BYTE) or (bytes[1].toInt() shl Byte.SIZE_BITS)).toShort()
        )

    /** The steps of a byte's numbers on either side of nought. */
    private const val STEPS = 127f

    /** A byte's bits read as a number of 0..255, not of its sign. */
    private const val UNSIGNED_BYTE = 0xFF
}
