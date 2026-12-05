package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V54__text_vectors_in_int8::class.java)

/**
 * THE VECTORS OF THE TEXTS KEPT A BYTE A NUMBER, not two (owner, 2026-12-05: ficbook's 3.8 million of them took 7.5 GB
 * in half precision): every vector read in half precision and written anew a byte a number ([HalfToBytes]). The items a
 * portion at a time, by a range of their numbers the index finds, each portion kept as it is done, how far told in the
 * log. Done again from its start if broken off: a vector is of half precision when it is as long as its encoder's of
 * the last item it has a vector of, those written last of all, at once.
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
            // The vectors told of half precision by, last of all and at once
            last.values.toSet().forEach { item -> written += portion(c, item, item, halfLength) { _, _ -> true } }
            c.commit()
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
                listOf(HalfToBytes.of(vec), item, key).forEachIndexed { i, value -> u.setObject(i + 1, value) }
                u.addBatch()
            }
            u.executeBatch()
        }
        return rows.size
    }

    private companion object {
        /** The items whose vectors are written and committed at a time. */
        const val PORTION = 1000

        /** The rows of the items read at a time. */
        const val STREAMED = 10_000
    }
}
