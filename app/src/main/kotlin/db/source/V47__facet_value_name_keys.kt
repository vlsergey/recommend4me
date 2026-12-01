package db.source

import io.github.vlsergey.recommend4me.item.NameKey
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V47__facet_value_name_keys::class.java)

/**
 * THE KEY OF EVERY VALUE'S NAME KEPT WITH IT ([NameKey], owner, 2026-11-28), and found by its index: a site's tag or
 * fandom seen first is bound to the normalized one of its name by the keys alone, not by every name of every site read
 * at every work written. Every value named before given its key, a facet at a time, a portion of its values at a time,
 * each kept as it is done and how far told in the log; a value given its key is left, so a migration broken off goes on
 * from where it stopped. The column is added before it (V46), asked of every value and its index made after it (V48).
 */
@Suppress("ClassName")
class V47__facet_value_name_keys : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            // A long start followed in the log (2026-11-18: the file locked by the migration, nothing else tells)
            val progress = LoggedProgress(log, "names of the facets' values keyed", unkeyed(c))
            facets(c).forEach { facet -> keyed(c, facet, progress) }
            progress.ended()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    private fun facets(c: Connection): List<String> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT DISTINCT facet FROM facet_value").use { r ->
                buildList { while (r.next()) add(r.getString(1)) }
            }
        }

    /** How many values of every facet are not keyed yet. */
    private fun unkeyed(c: Connection): Long =
        c.createStatement().use { s ->
            s.executeQuery("SELECT COUNT(*) FROM facet_value WHERE name_key IS NULL").use { r ->
                r.next()
                r.getLong(1)
            }
        }

    /** The values of the [facet] not keyed yet given their keys, each portion told to the [progress]. */
    private fun keyed(c: Connection, facet: String, progress: LoggedProgress) {
        val names =
            c.prepareStatement(UNKEYED).use { s ->
                s.setString(1, facet)
                s.executeQuery().use { r -> buildList { while (r.next()) add(r.getString(1) to r.getString(2)) } }
            }
        c.prepareStatement("UPDATE facet_value SET name_key = ? WHERE facet = ? AND value_key = ?").use { s ->
            names.chunked(PORTION).forEach { portion ->
                portion.forEach { (key, name) ->
                    s.setString(KEY_AT, NameKey.of(name).take(NAME_LENGTH))
                    s.setString(FACET_AT, facet)
                    s.setString(VALUE_AT, key)
                    s.addBatch()
                }
                s.executeBatch()
                c.commit()
                progress.advance(portion.size.toLong())
            }
        }
    }

    private companion object {
        const val UNKEYED = "SELECT value_key, name FROM facet_value WHERE facet = ? AND name_key IS NULL"

        /** The places of the parameters of the update: the key, the facet, the value's key. */
        const val KEY_AT = 1
        const val FACET_AT = 2
        const val VALUE_AT = 3

        /** The values keyed at a time. */
        const val PORTION = 10_000

        /** The length of a name, and of its key. */
        const val NAME_LENGTH = 1000
    }
}
