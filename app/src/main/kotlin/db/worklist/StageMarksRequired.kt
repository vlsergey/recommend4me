package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(StageMarksRequired::class.java)

/**
 * THE MARKS OF THE STAGES MADE THE DATES THEIR SOURCES REQUIRE (owner, 2026-12-14: "there must be no notion of a pass,
 * of its horizon and the rest"): an index of the list of before kept of every stage, scope and source the date the
 * stage did every change up to (`mark:<stage>:<scope>:<source>`), of a pass under way when it began
 * (`sweep:<stage>:<scope>`) and its horizons (`horizon:<stage>:<scope>:<source>`); a stage to be done of every work
 * again was marked at nought. Now a source keeps the date its works are to be done after (`required:<stage>:<source>`),
 * and every work when the stage last did it. A mark at nought is made such a date: the earliest beginning of the passes
 * of the stage under way of the scopes marked at nought — what a pass begun after the mark did of a work is dated by
 * its beginning, so it is not done again —, now of a scope of none; the rest goes — what a work's data changed since
 * the stage did it makes it due of itself. A file of no mark of before is left as it is. Told in the log.
 */
object StageMarksRequired : DuckMigration {

    override fun migrate(connection: DuckDBConnection, name: String) {
        val kept = read(connection)
        if (kept.isEmpty()) return
        val now = System.currentTimeMillis()
        val began = HashMap<Pair<String, String>, Long>()
        kept.forEach { (key, value) ->
            val parts = key.split(':')
            if (parts[0] == SWEEP && parts.size == SWEEP_PARTS) began[parts[1] to parts[2]] = value.toLong()
        }
        val required = HashMap<String, Long>()
        kept.forEach { (key, value) ->
            val parts = key.split(':', limit = MARK_PARTS)
            if (parts[0] == MARK && parts.size == MARK_PARTS && value.toLongOrNull() == 0L) {
                val stage = parts[1]
                required.merge("required:$stage:${parts[MARK_PARTS - 1]}", began[stage to parts[2]] ?: now, ::minOf)
            }
        }
        write(connection, required)
        log.info(
            "{}: the marks of the stages of before made the dates their sources require: {} marks, passes and " +
                "horizons gone, {} dates required ({})",
            name,
            kept.size,
            required.size,
            required.keys.sorted().joinToString(),
        )
    }

    /** The marks, passes and horizons of before the file keeps, by their keys. */
    private fun read(connection: DuckDBConnection): Map<String, String> =
        connection.createStatement().use { s ->
            s.executeQuery("SELECT name, content FROM list_mark WHERE regexp_matches(name, '$OLD')").use {
                buildMap { while (it.next()) put(it.getString(1), it.getString(2)) }
            }
        }

    /** The marks of before gone and the dates [required] kept, in one transaction. */
    private fun write(connection: DuckDBConnection, required: Map<String, Long>) {
        connection.autoCommit = false
        try {
            connection.createStatement().use { it.execute("DELETE FROM list_mark WHERE regexp_matches(name, '$OLD')") }
            connection.prepareStatement("INSERT INTO list_mark (name, content) VALUES (?, ?)").use { insert ->
                required.forEach { (key, at) ->
                    insert.setString(1, key)
                    insert.setString(2, at.toString())
                    insert.addBatch()
                }
                insert.executeBatch()
            }
            connection.commit()
        } catch (failed: java.sql.SQLException) {
            connection.rollback()
            throw failed
        } finally {
            connection.autoCommit = true
        }
    }

    private const val OLD = "^(mark|sweep|horizon):"
    private const val MARK = "mark"
    private const val SWEEP = "sweep"
    private const val MARK_PARTS = 4
    private const val SWEEP_PARTS = 3
}
