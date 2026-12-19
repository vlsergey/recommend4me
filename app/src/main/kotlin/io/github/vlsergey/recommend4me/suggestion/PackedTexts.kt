package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.HalfMatrix
import io.github.vlsergey.recommend4me.matrix.PackedRows
import io.github.vlsergey.recommend4me.vector.ByteVectors

/** Text rows, in the order of [Gathered], still one signed byte per coordinate and a half-precision scale. */
internal class PackedTexts(items: Int, private val dim: Int) {
    private val slots = IntArray(items) { -1 }
    private val rows = IntArray(items)
    private val packed = ArrayList<ByteArray>()

    /** The first vector assigns a row. A later one replaces it in place. */
    fun put(item: Int, bytes: ByteArray) {
        if (bytes.size != dim + Short.SIZE_BYTES) return
        val at = slots[item]
        if (at < 0) {
            rows[packed.size] = item
            slots[item] = packed.size
            packed += bytes
        } else packed[at] = bytes
    }

    /** Keep just the ordered rows once the portion is read. */
    fun prepared(name: String) =
        PackedBlock(name, dim, rows.copyOf(packed.size), PackedRows(packed, dim + Short.SIZE_BYTES))
}

/** Compact input for every walk of this field. The half-precision matrix lives for one active portion. */
internal class PackedBlock(
    private val name: String,
    private val dim: Int,
    val rows: IntArray,
    private val packed: PackedRows,
) {
    fun block(card: Cublas?): InputBlock {
        val host = HalfMatrix(rows.size, dim)
        val onCard = card?.let { PackedOnCard.put(it, packed, dim, rows, host) }
        if (onCard == null) for (i in rows.indices) host.putHalves(i, ByteVectors.halves(packed.row(i)))
        return InputBlock(name, host, rows, onCard)
    }
}
