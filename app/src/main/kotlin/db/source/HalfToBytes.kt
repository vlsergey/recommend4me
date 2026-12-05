package db.source

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A vector kept in half precision, little-endian, written anew a byte a number: its scale — the largest of its numbers
 * by size, float16 little-endian — and every number a signed byte of -127..127 of it, as the application keeps them
 * since V54 ([io.github.vlsergey.recommend4me.vector.ByteVectors], its code copied here: a migration does what it did
 * as it was written, whatever the application's code becomes).
 */
internal object HalfToBytes {

    fun of(half: ByteArray): ByteArray = int8(fromHalf(half))

    private fun fromHalf(bytes: ByteArray): FloatArray =
        FloatArray(bytes.size / HALF) {
            java.lang.Float.float16ToFloat(
                ((bytes[HALF * it].toInt() and UNSIGNED_BYTE) or (bytes[HALF * it + 1].toInt() shl Byte.SIZE_BITS))
                    .toShort()
            )
        }

    private fun int8(v: FloatArray): ByteArray {
        var scale = 0f
        for (x in v) scale = max(scale, abs(x))
        val out = ByteArray(HALF + v.size)
        val half = java.lang.Float.floatToFloat16(scale).toInt()
        out[0] = half.toByte()
        out[1] = (half shr Byte.SIZE_BITS).toByte()
        val kept = java.lang.Float.float16ToFloat(half.toShort())
        if (kept > 0f) for (k in v.indices) out[HALF + k] = (v[k] / kept * STEPS).roundToInt().toByte()
        return out
    }

    /** The steps of a byte's numbers on either side of nought. */
    private const val STEPS = 127f

    /** The bytes of a number of half precision. */
    private const val HALF = Short.SIZE_BYTES

    /** A byte's bits read as a number of 0..255, not of its sign. */
    private const val UNSIGNED_BYTE = 0xFF
}
