package io.github.vlsergey.recommend4me.matrix

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

/** Native host memory for a bulk copy to or from the card. */
sealed interface HostBuffer

internal fun HostBuffer.memory(): MemorySegment =
    when (this) {
        is Cublas.Pinned -> segment
        is HalfMatrix -> slice(0, rows)
        is PackedRows -> segment
    }

/** Rows of one fixed byte width in a contiguous native allocation shared by the workers of a fitting. */
class PackedRows(rows: List<ByteArray>, private val width: Int) : HostBuffer {
    internal val segment = Arena.ofAuto().allocate(rows.size.toLong() * width)

    init {
        rows.forEachIndexed { i, bytes ->
            require(bytes.size == width)
            MemorySegment.copy(bytes, 0, segment, ValueLayout.JAVA_BYTE, i.toLong() * width, width)
        }
    }

    /** A row in its original representation for decoding on the processor. */
    fun row(i: Int): ByteArray = memory().asSlice(i.toLong() * width, width.toLong()).toArray(ValueLayout.JAVA_BYTE)
}
