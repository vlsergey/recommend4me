package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V54__text_vectors_in_int8::class.java)

/**
 * THE VECTORS OF THE TEXTS KEPT A BYTE A NUMBER, not two (owner, 2026-12-05: ficbook's 3.8 million of them took 7.5 GB
 * in half precision): every vector read in half precision, little-endian, and written anew as its scale — the largest
 * of its numbers by size, float16 little-endian — and every number a signed byte of -127..127 of it, as the application
 * keeps them since ([io.github.vlsergey.recommend4me.vector.ByteVectors], its code copied here). The items a portion at
 * a time, by a range of their numbers the index finds, each portion kept as it is done, how far told in the log. Done
 * again from its start if broken off: a vector is of half precision when it is as long as its encoder's of the last
 * item it has a vector of, those written last of all.
 */
@Suppress("ClassName")
class V54__text_vectors_in_int8 : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val (items, last) = items(c)
        if (items.isEmpty()) return
        val halfLength = last.mapValues { (encoder, item) -> halfLength(c, item, encoder) }
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress =
                LoggedProgress(log, "items whose texts' vectors are kept a byte a number", items.size.toLong())
            var written = 0L
            items.chunked(PORTION).forEach { portion ->
                written +=
                    portion(c, portion.first(), portion.last(), halfLength) { item, encoder -> last[encoder] != item }
                c.commit()
                progress.advance(portion.size.toLong())
            }
            // The vectors told of half precision by, last of all
            last.values.toSet().forEach { item ->
                written += portion(c, item, item, halfLength) { _, _ -> true }
                c.commit()
            }
            progress.ended()
            log.info("the vectors of {} texts of {} items kept a byte a number", written, items.size)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /**
     * The items with a vector kept, in their order, and of every encoder the last item it has a vector of: of the index
     * of what is kept, the vectors not read.
     */
    private fun items(c: Connection): Pair<List<Long>, Map<String, Long>> {
        val items = ArrayList<Long>()
        val last = HashMap<String, Long>()
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT item_id, encoder FROM text_vector USE INDEX (text_vector_kept) ORDER BY item_id")
                .use { r ->
                    while (r.next()) {
                        val item = r.getLong(1)
                        if (items.lastOrNull() != item) items += item
                        last[r.getString(2)] = item
                    }
                }
        }
        return items to last
    }

    /** How long a vector of half precision of the [encoder] is: as its own of the [item], written last of all. */
    private fun halfLength(c: Connection, item: Long, encoder: String): Int =
        c.prepareStatement("SELECT OCTET_LENGTH(vec) FROM text_vector WHERE item_id = ? AND encoder = ? LIMIT 1").use {
            it.setLong(1, item)
            it.setString(2, encoder)
            it.executeQuery().use { r -> if (r.next()) r.getInt(1) else 0 }
        }

    /**
     * The vectors of the items [from]..[to] of half precision, of an item and an encoder [now] tells to write now,
     * written a byte a number; how many.
     */
    private fun portion(
        c: Connection,
        from: Long,
        to: Long,
        halfLength: Map<String, Int>,
        now: (Long, String) -> Boolean,
    ): Int {
        val rows = ArrayList<Triple<Long, String, ByteArray>>()
        c.prepareStatement("SELECT item_id, text_key, encoder, vec FROM text_vector WHERE item_id BETWEEN ? AND ?")
            .use {
                it.setLong(1, from)
                it.setLong(2, to)
                it.executeQuery().use { r ->
                    while (r.next()) {
                        val vec = r.getBytes(4)
                        val encoder = r.getString(3)
                        if (vec.size == halfLength[encoder] && now(r.getLong(1), encoder))
                            rows += Triple(r.getLong(1), r.getString(2), vec)
                    }
                }
            }
        if (rows.isEmpty()) return 0
        c.prepareStatement("UPDATE text_vector SET vec = ? WHERE item_id = ? AND text_key = ?").use { u ->
            rows.forEach { (item, key, vec) ->
                listOf(int8(fromHalf(vec)), item, key).forEachIndexed { i, value -> u.setObject(i + 1, value) }
                u.addBatch()
            }
            u.executeBatch()
        }
        return rows.size
    }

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
        val out = ByteArray(Short.SIZE_BYTES + v.size)
        val half = java.lang.Float.floatToFloat16(scale).toInt()
        out[0] = half.toByte()
        out[1] = (half shr Byte.SIZE_BITS).toByte()
        val kept = java.lang.Float.float16ToFloat(half.toShort())
        if (kept > 0f) for (k in v.indices) out[Short.SIZE_BYTES + k] = (v[k] / kept * STEPS).roundToInt().toByte()
        return out
    }

    private companion object {
        /** The items whose vectors are written and committed at a time. */
        const val PORTION = 1000

        /** The rows of the items read at a time. */
        const val STREAMED = 10_000

        /** The steps of a byte's numbers on either side of nought. */
        const val STEPS = 127f

        /** The bytes of a number of half precision. */
        const val HALF = Short.SIZE_BYTES

        /** A byte's bits read as a number of 0..255, not of its sign. */
        const val UNSIGNED_BYTE = 0xFF
    }
}
