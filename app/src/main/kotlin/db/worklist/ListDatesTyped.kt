package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ListDatesTyped::class.java)

/**
 * THE DATES OF THE INDEX OF THE LIST TYPED AS DATES (owner, 2026-12-15: "if every task's anchor is a timestamp now,
 * change the type of the field in the table, in OpenAPI and everywhere"): an index of before kept its dates as
 * milliseconds — of every item when it was updated and added, when every kind of its work's data changed (`<datum>_at`)
 * and when every stage last did it (`<stage>_done`), the dates set at once (`pending_date`) — and the dates of its
 * stages and sources as words among the facts told (`list_mark.content`). Now the columns are timestamps with their
 * zone, the milliseconds made the instants they counted, and a mark keeps a date apart from a word (`list_mark.dated`);
 * a word of no number stays a word. A file of no column of milliseconds is left as it is. Told in the log.
 */
object ListDatesTyped : DuckMigration {

    override fun migrate(connection: DuckDBConnection, name: String) {
        val columns = millisColumns(connection)
        if (columns.isEmpty()) return
        val started = System.currentTimeMillis()
        connection.autoCommit = false
        try {
            connection.createStatement().use { s ->
                columns.forEach { (table, column) ->
                    s.execute(
                        "ALTER TABLE $table ALTER $column SET DATA TYPE TIMESTAMP WITH TIME ZONE " +
                            "USING to_timestamp($column / 1000.0)"
                    )
                }
                s.execute("ALTER TABLE list_mark ALTER content DROP NOT NULL")
                s.execute("ALTER TABLE list_mark ADD COLUMN IF NOT EXISTS dated TIMESTAMP WITH TIME ZONE")
                s.execute(
                    "UPDATE list_mark SET dated = to_timestamp(TRY_CAST(content AS BIGINT) / 1000.0), content = NULL " +
                        "WHERE TRY_CAST(content AS BIGINT) IS NOT NULL"
                )
            }
            connection.commit()
        } catch (e: java.sql.SQLException) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
        log.info(
            "{}: the dates of the index typed as dates in {} ms: {}",
            name,
            System.currentTimeMillis() - started,
            columns.joinToString { (table, column) -> "$table.$column" },
        )
    }

    /** The columns of milliseconds the file keeps: of the items, their dates; the dates set at once. */
    private fun millisColumns(connection: DuckDBConnection): List<Pair<String, String>> =
        connection.createStatement().use { s ->
            s.executeQuery(
                    "SELECT table_name, column_name FROM information_schema.columns WHERE data_type = 'BIGINT' AND " +
                        "((table_name = 'item' AND (column_name IN ('updated', 'added') OR " +
                        "regexp_matches(column_name, '_(at|done)$'))) OR " +
                        "(table_name = 'pending_date' AND column_name = 'content'))"
                )
                .use { buildList { while (it.next()) add(it.getString(1) to it.getString(2)) } }
        }
}
