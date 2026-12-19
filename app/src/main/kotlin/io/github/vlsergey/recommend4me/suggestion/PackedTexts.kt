package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.HalfMatrix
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

    /** Only a reader of the host rows needs a second copy in half precision. */
    fun block(name: String, card: Cublas?): InputBlock {
        val items = rows.copyOf(packed.size)
        val data = packed.toList()
        val width = dim
        val onCard = card?.let { PackedOnCard.put(it, data, width, items) }
        return InputBlock(name, width, items, onCard) {
            val host = HalfMatrix(data.size, width)
            data.forEachIndexed { i, bytes -> host.putHalves(i, ByteVectors.halves(bytes)) }
            host
        }
    }
}
