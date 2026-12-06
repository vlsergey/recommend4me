package db.ficbook

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import java.sql.PreparedStatement
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V8__facets_of_one_value_in_the_item_row::class.java)

/**
 * THE FACETS FICBOOK GIVES A WORK ONE VALUE OF AT MOST — its direction, age rating and status — in columns of the
 * item's row (item/ItemFacetColumns.kt, SingleFacets.columnOf), not in rows of item_facet (owner, 2026-12-06:
 * "direction, age rating, status are all singular: columns of the table of the works, not a table of key/key/value;
 * maybe even an enum"): each an `ENUM` of the site's closed list of values, a value the site gives otherwise refused as
 * it is written; 4.2 million rows of item_facet of 1.4 million works go.
 *
 * Run outside a transaction, a portion of the works at a time by their numbers, each kept, telling the log how far it
 * is: a work's value moved — the first the site listed of one that had more —, then its rows go; a run broken off is
 * done again from the start, a portion moved before finding no rows to move.
 */
@Suppress("ClassName")
class V8__facets_of_one_value_in_the_item_row : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            COLUMNS.forEach { (facet, type) ->
                execute(c, "ALTER TABLE item ADD COLUMN IF NOT EXISTS ${column(facet)} $type")
            }
            c.commit()
            moved(c)
            COLUMNS.keys.forEach { facet ->
                execute(c, "CREATE INDEX IF NOT EXISTS item_by_${column(facet)} ON item(${column(facet)})")
            }
            c.commit()
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** Every work's values of the facets moved to its row and their rows removed, a portion of the works at a time. */
    private fun moved(c: Connection) {
        val last =
            c.prepareStatement("SELECT MAX(internal_id) FROM item").use { s ->
                s.executeQuery().use { r -> if (r.next()) r.getLong(1) else 0L }
            }
        val progress = LoggedProgress(log, "ficbook: works whose facets of one value are moved to their rows", last)
        val facets = COLUMNS.keys.joinToString { "'$it'" }
        val read =
            "SELECT item_id, facet, value_key FROM item_facet WHERE item_id BETWEEN ? AND ? AND facet IN ($facets) " +
                "ORDER BY item_id, facet, position"
        val write = "UPDATE item SET ${COLUMNS.keys.joinToString { "${column(it)} = ?" }} WHERE internal_id = ?"
        val delete = "DELETE FROM item_facet WHERE item_id BETWEEN ? AND ? AND facet IN ($facets)"
        c.prepareStatement(read).use { r ->
            c.prepareStatement(write).use { w ->
                c.prepareStatement(delete).use { d ->
                    for (from in 1L..last step PORTION) {
                        val to = minOf(from + PORTION - 1, last)
                        portion(r, w, d, from, to)
                        c.commit()
                        progress.advance(to - from + 1)
                    }
                }
            }
        }
        progress.ended()
    }

    /** The values of the works numbered [from] to [to] written in their rows, their rows of item_facet removed. */
    private fun portion(
        read: PreparedStatement,
        write: PreparedStatement,
        delete: PreparedStatement,
        from: Long,
        to: Long,
    ) {
        read.setLong(1, from)
        read.setLong(2, to)
        val values = HashMap<Long, MutableMap<String, String>>()
        read.executeQuery().use { r ->
            while (r.next()) {
                val own = values.getOrPut(r.getLong("item_id")) { HashMap() }
                own.putIfAbsent(r.getString("facet"), r.getString("value_key"))
            }
        }
        if (values.isEmpty()) return
        values.forEach { (item, own) ->
            COLUMNS.keys.forEachIndexed { i, facet -> write.setString(i + 1, own[facet]) }
            write.setLong(COLUMNS.size + 1, item)
            write.addBatch()
        }
        write.executeBatch()
        delete.setLong(1, from)
        delete.setLong(2, to)
        delete.executeUpdate()
    }

    private fun execute(c: Connection, sql: String) = c.createStatement().use { it.execute(sql) }

    private companion object {
        /** The works moved at a time: memory and the size of a commit, not meaning. */
        const val PORTION = 10_000L

        /** The facets of one value and the types of their columns: the site's closed lists of values. */
        val COLUMNS =
            linkedMapOf(
                "direction" to "ENUM('gen', 'het', 'slash', 'femslash', 'mixed', 'other', 'article')",
                "age-rating-site" to "ENUM('g', 'pg-13', 'r', 'nc-17', 'nc-21')",
                "status" to "ENUM('finished', 'in-progress', 'frozen')",
            )

        /** The column of the facet's value: as the application names it, copied (SingleFacets.columnOf). */
        fun column(facet: String) = "facet_" + facet.replace('-', '_')
    }
}
