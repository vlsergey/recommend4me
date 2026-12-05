package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V56__value_vectors_in_int8::class.java)

/**
 * THE VECTORS OF THE NAMES OF THE VALUES KEPT A BYTE A NUMBER, as the texts' are since V54 (owner, 2026-12-05: aff's
 * took 1.5 GB in half precision): every vector of `facet_value_vector` read in half precision and written anew a byte a
 * number ([HalfToBytes]). Facet after facet, a portion of its values at a time in the order of their keys, each kept as
 * it is done, how far told in the log. Done again from its start if broken off: a vector is of half precision when it
 * is as long as its encoder's last one in that order, those written last of all, at once.
 */
@Suppress("ClassName")
class V56__value_vectors_in_int8 : BaseJavaMigration() {

    /** A value of a facet. */
    private data class Key(val facet: String, val value: String)

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val (facets, last, count) = lasts(c)
        if (count == 0L) return
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val ends = last.mapValues { (_, key) -> read(c, key) }
            val halfLength = ends.mapValues { (_, vec) -> vec.size }
            val progress = LoggedProgress(log, "the vectors of the values' names kept a byte a number", count)
            facets.forEach { facet ->
                var after = ""
                while (true) {
                    val read = portion(c, facet, after)
                    if (read.isEmpty()) break
                    after = read.last().first.value
                    write(
                        c,
                        read.filter { (key, encoder, vec) -> vec.size == halfLength[encoder] && key != last[encoder] },
                    )
                    progress.advance(read.size.toLong())
                }
            }
            // The vectors told of half precision by, last of all and at once
            write(c, last.map { (encoder, key) -> Triple(key, encoder, ends.getValue(encoder)) })
            progress.ended()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /**
     * The facets in their order, of every encoder its last value in the order of the facets and their values, and how
     * many vectors there are: of the keys alone, the vectors not read.
     */
    private fun lasts(c: Connection): Triple<List<String>, Map<String, Key>, Long> {
        val facets = ArrayList<String>()
        val last = HashMap<String, Key>()
        var count = 0L
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT facet, value_key, encoder FROM facet_value_vector ORDER BY facet, value_key").use { r
                ->
                while (r.next()) {
                    val facet = r.getString(1)
                    if (facets.lastOrNull() != facet) facets += facet
                    last[r.getString("encoder")] = Key(facet, r.getString(2))
                    count++
                }
            }
        }
        return Triple(facets, last, count)
    }

    private fun read(c: Connection, key: Key): ByteArray =
        c.prepareStatement("SELECT vec FROM facet_value_vector WHERE facet = ? AND value_key = ?").use {
            it.setString(1, key.facet)
            it.setString(2, key.value)
            it.executeQuery().use { r ->
                r.next()
                r.getBytes(1)
            }
        }

    /** The values of the [facet] after the key [after], a portion of them. */
    private fun portion(c: Connection, facet: String, after: String): List<Triple<Key, String, ByteArray>> =
        c.prepareStatement(
                "SELECT value_key, encoder, vec FROM facet_value_vector WHERE facet = ? AND value_key > ? " +
                    "ORDER BY value_key LIMIT ?"
            )
            .use {
                listOf(facet, after, PORTION).forEachIndexed { i, value -> it.setObject(i + 1, value) }
                it.executeQuery().use { r ->
                    val out = ArrayList<Triple<Key, String, ByteArray>>()
                    while (r.next()) out += Triple(Key(facet, r.getString(1)), r.getString(2), r.getBytes("vec"))
                    out
                }
            }

    private fun write(c: Connection, rows: List<Triple<Key, String, ByteArray>>) {
        if (rows.isNotEmpty())
            c.prepareStatement("UPDATE facet_value_vector SET vec = ? WHERE facet = ? AND value_key = ?").use { u ->
                rows.forEach { (key, _, vec) ->
                    listOf(HalfToBytes.of(vec), key.facet, key.value).forEachIndexed { i, value ->
                        u.setObject(i + 1, value)
                    }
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
