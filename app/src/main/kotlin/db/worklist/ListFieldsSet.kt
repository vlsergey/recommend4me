package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import org.duckdb.DuckDBConnection
import org.jooq.DSLContext
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ListFieldsSet::class.java)

/**
 * The old marked flag also included grades and interest. Rebuild it from field answers of the normalized works,
 * including all their site items and fields closed with an empty answer. Keep the documents and stage dates intact.
 */
class ListFieldsSet(private val dictionaries: DSLContext) : DuckMigration {
    override fun migrate(connection: DuckDBConnection, name: String) {
        val old =
            connection.createStatement().use { s ->
                s.executeQuery(
                        "SELECT table_name FROM information_schema.columns WHERE table_schema = 'main' " +
                            "AND table_name IN ('item', 'pending_values') AND column_name = 'marked'"
                    )
                    .use { rows -> buildSet { while (rows.next()) add(rows.getString(1)) } }
            }
        if (old.isEmpty()) return
        connection.autoCommit = false
        var committed = false
        try {
            connection.createStatement().use { s ->
                if ("item" in old) {
                    s.execute("CREATE TEMP TABLE answered_items (item_key VARCHAR NOT NULL)")
                    answers(connection)
                    val answered = "item_key IN (SELECT item_key FROM answered_items)"
                    s.executeUpdate("UPDATE item SET marked = ($answered) WHERE marked <> ($answered)")
                    s.execute("DROP TABLE answered_items")
                    s.execute("ALTER TABLE item RENAME COLUMN marked TO fields_set")
                }
                if ("pending_values" in old) s.execute("ALTER TABLE pending_values DROP COLUMN marked")
            }
            connection.commit()
            committed = true
            log.info("{}: fields_set rebuilt from answers, independent of grades and interest", name)
        } finally {
            if (!committed) connection.rollback()
            connection.autoCommit = true
        }
    }

    private fun answers(connection: DuckDBConnection) {
        connection.createAppender("temp", DuckDBConnection.DEFAULT_SCHEMA, "answered_items").use { out ->
            dictionaries
                .fetchLazy(
                    "SELECT s.source, s.item FROM " +
                        "(SELECT work FROM work_facet_correction UNION SELECT work FROM work_facet_complete) a " +
                        "JOIN site_work s ON s.normalized = a.work"
                )
                .use { rows ->
                    rows.forEach { row ->
                        out.beginRow()
                        out.append("${row.get(0)}/${row.get(1)}")
                        out.endRow()
                    }
                }
        }
    }
}
