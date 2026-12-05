package io.github.vlsergey.recommend4me.database

import io.github.vlsergey.recommend4me.api.DatabaseApi
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.api.model.DatabaseRows
import io.github.vlsergey.recommend4me.api.model.DatabaseStatement
import io.github.vlsergey.recommend4me.api.model.DatabaseWritten
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import org.duckdb.DuckDBResultSetMetaData
import org.duckdb.StatementReturnType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * A QUERY OF ANY DATABASE FILE WHILE THE APPLICATION RUNS (user, 2026-11-18: "a way to run queries against the
 * databases without stopping the application"): for whoever looks into the data, the owner or an agent, through the
 * pools the application holds — an H2 file and a DuckDB file are open in one process alone: the DuckDB files too, the
 * index of the list and the stores of the duplicates. And A STATEMENT THAT WRITES, apart ([executeDatabase]; owner,
 * 2026-12-03: "a utility handle for running arbitrary SQL without stopping the application"): for whoever fixes the
 * data by hand, committed once it ran.
 *
 * Nothing is written by a query: the statement runs in a transaction rolled back after, and one that is no query is
 * refused before it runs — by H2 itself (`executeQuery`), of DuckDB by what its statement prepared returns: a copy to a
 * file, an attachment, a setting are of no transaction. A query reads what was committed and holds no row another
 * transaction writes.
 */
@RestController
class DatabaseQueries(
    private val databases: Databases,
    private val app: AppDatabase,
    private val lists: ListIndexes,
) : DatabaseApi {

    private fun files(): Map<String, Database> = (databases.all() + app.database).associateBy { it.name }

    /** The DuckDB files: of every content type its index of the list and its stores of the duplicates. */
    private fun duckFiles(): Map<String, DuckDatabase> =
        (databases.typeIds().map(lists::store) + databases.duckFiles()).associateBy { it.name }

    override fun listDatabases(): ResponseEntity<List<String>> =
        ResponseEntity.ok((files().keys + duckFiles().keys).sorted())

    override fun queryDatabase(databaseQuery: DatabaseQuery): ResponseEntity<DatabaseRows> {
        val h2 = files()[databaseQuery.database]
        val duck = if (h2 == null) duckFiles()[databaseQuery.database] else null
        if (h2 == null && duck == null) Refusal.NO_SUCH_DATABASE.notFound("No database ${databaseQuery.database}")
        val limit = (databaseQuery.limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        val started = System.currentTimeMillis()
        val query = { c: Connection ->
            try {
                read(c, databaseQuery.sql, limit)
            } catch (e: SQLException) {
                DatabaseRows(emptyList(), emptyList(), false, error = e.message)
            }
        }
        // A file of DuckDB read by a connection of its own, made of the one it holds: what was committed
        val rows = h2?.dsl?.connectionResult(query) ?: duck!!.connection().use(query)
        return ResponseEntity.ok(rows.copy(millis = System.currentTimeMillis() - started))
    }

    override fun executeDatabase(databaseStatement: DatabaseStatement): ResponseEntity<DatabaseWritten> {
        val h2 = files()[databaseStatement.database]
        val duck = if (h2 == null) duckFiles()[databaseStatement.database] else null
        if (h2 == null && duck == null) Refusal.NO_SUCH_DATABASE.notFound("No database ${databaseStatement.database}")
        val started = System.currentTimeMillis()
        val run = { c: Connection ->
            try {
                write(c, databaseStatement.sql)
            } catch (e: SQLException) {
                DatabaseWritten(error = e.message)
            }
        }
        val written = h2?.dsl?.connectionResult(run) ?: duck!!.connection().use(run)
        return ResponseEntity.ok(written.copy(millis = System.currentTimeMillis() - started))
    }

    /** The statement [sql] run in a transaction of its own, committed once it ran, rolled back of an error. */
    private fun write(c: Connection, sql: String): DatabaseWritten {
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val rows =
                c.createStatement().use { statement ->
                    statement.queryTimeout = TIMEOUT_SECONDS
                    statement.execute(sql)
                    statement.largeUpdateCount.takeIf { it >= 0 }
                }
            c.commit()
            return DatabaseWritten(rows = rows)
        } catch (e: SQLException) {
            c.rollback()
            throw e
        } finally {
            c.autoCommit = autoCommit
            // The session given back to the pool with no time of a statement, as of a query
            c.createStatement().use { it.queryTimeout = 0 }
        }
    }

    /** The rows of [sql], at most [limit], in a transaction rolled back whatever it did. */
    private fun read(c: Connection, sql: String, limit: Int): DatabaseRows {
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            c.prepareStatement(sql).use { statement ->
                val returns = (statement.metaData as? DuckDBResultSetMetaData)?.returnType
                if (returns != null && returns != StatementReturnType.QUERY_RESULT)
                    return DatabaseRows(
                        emptyList(),
                        emptyList(),
                        false,
                        error = "Only a query is run: this is $returns",
                    )
                statement.queryTimeout = TIMEOUT_SECONDS
                // One more than asked: whether there are more
                statement.maxRows = limit + 1
                statement.executeQuery().use { result ->
                    val columns = (1..result.metaData.columnCount).map { result.metaData.getColumnLabel(it) }
                    val rows = mutableListOf<List<String?>>()
                    while (result.next() && rows.size <= limit) rows += columns.indices.map { cell(result, it + 1) }
                    val truncated = rows.size > limit
                    return DatabaseRows(columns, if (truncated) rows.subList(0, limit) else rows, truncated)
                }
            }
        } finally {
            c.rollback()
            c.autoCommit = autoCommit
            // H2 sets the time of a statement on its session, which the pool gives the next one asking: a query of the
            // start kept a minute so and was cut off (2026-11-19) — the session given back with none
            c.createStatement().use { it.queryTimeout = 0 }
        }
    }

    /** A cell as text: bytes by their count, an array by its items. */
    private fun cell(result: ResultSet, column: Int): String? =
        when (val value = result.getObject(column)) {
            null -> null
            is ByteArray -> "<${value.size} bytes>"
            is java.sql.Array -> (value.array as Array<*>).joinToString(prefix = "[", postfix = "]")
            else -> value.toString()
        }

    private companion object {
        /** The rows answered when the query names no limit. */
        const val DEFAULT_LIMIT = 1000

        /** The rows answered at most: the answer is held whole in the memory. */
        const val MAX_LIMIT = 100_000

        /** The time a query is given. */
        const val TIMEOUT_SECONDS = 60
    }
}
