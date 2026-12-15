package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import java.sql.PreparedStatement
import java.time.Duration
import java.time.Instant
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V73__part_encoding_dated::class.java)

/**
 * THE CHAPTERS KEPT DATED (owner, 2026-12-15: "for every existing chapter set the time of its loading yesterday, if
 * there is no way to know it better; the time of its vectorization today, if encoded_hash == content_hash"): of every
 * part the text is taken for changed a day before the migration — when it was read is known of no part —, and a part
 * whose windows were encoded of its text of now, with their pieces and full-text vectors, for encoded as the migration
 * runs; a part whose windows are of another text, or which waits for its pieces or full-text vectors still, has no date
 * of its encoding, and is encoded first. A portion of the items at a time, by their numbers, each kept as it is done,
 * how far told in the log, how many dated told at its end; done again from its start if broken off.
 */
@Suppress("ClassName")
class V73__part_encoding_dated : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val last = lastNumber(c)
        if (last == 0L) return
        val now = Instant.now()
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val progress = LoggedProgress(log, "the chapters dated", last)
            var all = 0L
            var encoded = 0L
            var from = 0L
            while (from < last) {
                val to = minOf(from + PORTION, last)
                all += c.portion(dating(now), from, to) { it.executeUpdate().toLong() }
                encoded +=
                    c.portion(COUNTED, from, to) { q -> q.executeQuery().use { if (it.next()) it.getLong(1) else 0L } }
                c.commit()
                progress.advance(to - from)
                from = to
            }
            progress.ended()
            log.info("The chapters dated: {} parts, {} of them encoded of their texts of now", all, encoded)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The statement [sql] of the items after [from] up to [to], its two parameters, run by [run]. */
    private fun <T> Connection.portion(sql: String, from: Long, to: Long, run: (PreparedStatement) -> T): T =
        prepareStatement(sql).use {
            it.setLong(1, from)
            it.setLong(2, to)
            run(it)
        }

    /**
     * The statement dating the parts of the items of a portion, the migration running [now]: their texts changed a day
     * before, those encoded of their texts of now, pieces and full-text vectors made, encoded [now].
     */
    private fun dating(now: Instant): String =
        "UPDATE part SET text_changed_at = ${at(now.minus(Duration.ofDays(1)))}, encoded_at = CASE WHEN " +
            "encoded_hash = content_hash AND pieces IS NOT NULL AND full_text IS NOT NULL THEN ${at(now)} END " +
            "WHERE item_id > ? AND item_id <= ?"

    /** The [instant] as a literal of the SQL of H2. */
    private fun at(instant: Instant) = "TIMESTAMP WITH TIME ZONE '$instant'"

    /** The greatest number of an item with a part; 0 of none. */
    private fun lastNumber(c: Connection): Long =
        c.createStatement().use { s ->
            s.executeQuery("SELECT COALESCE(MAX(item_id), 0) FROM part").use { r -> if (r.next()) r.getLong(1) else 0L }
        }

    private companion object {
        /** The items of a portion, by their numbers. */
        const val PORTION = 10_000L

        /** How many parts of the items of a portion are dated encoded. */
        const val COUNTED = "SELECT COUNT(*) FROM part WHERE item_id > ? AND item_id <= ? AND encoded_at IS NOT NULL"
    }
}
