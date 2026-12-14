package io.github.vlsergey.recommend4me.database

import java.sql.SQLException
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(DuckRenames::class.java)

/**
 * A COLUMN OF A DUCKDB FILE NAMED ANEW: the [column] of the [table] is the column [to] now, and what names it in the
 * rows is named anew by the statements [then] — the keys of the marks of a stage named by it. What a file of a version
 * before keeps under the old name is kept, not made again ([DuckReshaping] would drop the old column and add the new
 * one empty).
 */
class DuckRename(val table: String, val column: String, val to: String, val then: List<String>)

/**
 * A CONVERSION OF WHAT A DUCKDB FILE OF A VERSION BEFORE KEEPS INTO WHAT THIS ONE KEEPS, run as the file is opened,
 * after its renames ([DuckRenames]): it finds itself whether the file is of before, and does nothing of one that is
 * not. Its code is in the package of the migrations (`db.<kind>`), and it tells the log what it did.
 */
fun interface DuckMigration {
    /** The file of the [connection], named [name] where it is listed, brought to what this version keeps. */
    fun migrate(connection: DuckDBConnection, name: String)
}

/**
 * THE COLUMNS OF A DUCKDB FILE NAMED ANEW AS IT IS OPENED ([DuckDatabase]), before it is compared with its script: of
 * every rename whose old column the file has and whose new one it has not, the column renamed and its statements run,
 * in one transaction — a rename failed leaves the file as it was.
 */
internal object DuckRenames {

    /** The [renames] the file of the [connection] is due done; the names of the columns renamed. */
    fun done(connection: DuckDBConnection, renames: List<DuckRename>, name: String): List<String> {
        val columns = DuckTables.columnsOf(connection)
        val due = renames.filter { r ->
            val names = columns[r.table].orEmpty().map { it.name }
            r.column in names && r.to !in names
        }
        return if (due.isEmpty()) emptyList() else renamed(connection, due, name)
    }

    /** The [due] renames done in one transaction: the names of the columns renamed, none of a rename failed. */
    private fun renamed(connection: DuckDBConnection, due: List<DuckRename>, name: String): List<String> {
        connection.autoCommit = false
        return try {
            connection.createStatement().use { s ->
                due.forEach { r ->
                    s.execute("ALTER TABLE ${r.table} RENAME COLUMN ${r.column} TO ${r.to}")
                    r.then.forEach(s::execute)
                }
            }
            connection.commit()
            due.map { "${it.table}.${it.column} -> ${it.to}" }
        } catch (failed: SQLException) {
            log.warn("{}: the columns {} not renamed: {}", name, due.map { it.column }, failed.message)
            connection.rollback()
            emptyList()
        } finally {
            connection.autoCommit = true
        }
    }
}
