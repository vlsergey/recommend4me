package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V55__phrase_vectors_in_int8::class.java)

/**
 * THE VECTORS OF THE SHORT TEXTS KEPT A BYTE A NUMBER, as the texts' are since V54 (owner, 2026-12-05: f95zone's took
 * 1.4 GB in half precision): every vector of `phrase_vector` read in half precision and written anew a byte a number
 * ([HalfToBytes]). A portion of the rows at a time in the order of their keys, each kept as it is done, how far told in
 * the log. Done again from its start if broken off: a vector is of half precision when it is as long as its encoder's
 * last one in that order, those written last of all, at once.
 */
@Suppress("ClassName")
class V55__phrase_vectors_in_int8 : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val (last, count) = lasts(c)
        if (count == 0L) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val ends = last.mapValues { (_, key) -> read(c, key) }
            val halfLength = ends.mapValues { (_, vec) -> vec.size }
            val progress = LoggedProgress(log, "the vectors of short texts kept a byte a number", count)
            var after = Long.MIN_VALUE
            while (true) {
                val read = portion(c, after)
                if (read.isEmpty()) break
                after = read.last().first
                write(c, read.filter { (key, encoder, vec) -> vec.size == halfLength[encoder] && key != last[encoder] })
                progress.advance(read.size.toLong())
            }
            // The vectors told of half precision by, last of all and at once
            write(c, last.map { (encoder, key) -> Triple(key, encoder, ends.getValue(encoder)) })
            progress.ended()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** Of every encoder its last key, and how many vectors there are: of the keys alone, the vectors not read. */
    private fun lasts(c: Connection): Pair<Map<String, Long>, Long> {
        val last = HashMap<String, Long>()
        var count = 0L
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT text_key, encoder FROM phrase_vector ORDER BY text_key").use { r ->
                while (r.next()) {
                    last[r.getString(2)] = r.getLong(1)
                    count++
                }
            }
        }
        return last to count
    }

    private fun read(c: Connection, key: Long): ByteArray =
        c.prepareStatement("SELECT vec FROM phrase_vector WHERE text_key = ?").use {
            it.setLong(1, key)
            it.executeQuery().use { r ->
                r.next()
                r.getBytes(1)
            }
        }

    /** The rows after the key [after], a portion of them. */
    private fun portion(c: Connection, after: Long): List<Triple<Long, String, ByteArray>> =
        c.prepareStatement(
                "SELECT text_key, encoder, vec FROM phrase_vector WHERE text_key > ? ORDER BY text_key LIMIT ?"
            )
            .use {
                it.setLong(1, after)
                it.setInt(2, PORTION)
                it.executeQuery().use { r ->
                    val out = ArrayList<Triple<Long, String, ByteArray>>()
                    while (r.next()) out += Triple(r.getLong(1), r.getString(2), r.getBytes("vec"))
                    out
                }
            }

    private fun write(c: Connection, rows: List<Triple<Long, String, ByteArray>>) {
        if (rows.isNotEmpty())
            c.prepareStatement("UPDATE phrase_vector SET vec = ? WHERE text_key = ?").use { u ->
                rows.forEach { (key, _, vec) ->
                    u.setBytes(1, HalfToBytes.of(vec))
                    u.setLong(2, key)
                    u.addBatch()
                }
                u.executeBatch()
            }
        c.commit()
    }

    private companion object {
        /** The rows read and written at a time. */
        const val PORTION = 5000

        /** The rows of the keys read at a time. */
        const val STREAMED = 10_000
    }
}
