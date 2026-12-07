package io.github.vlsergey.recommend4me.database

import io.github.vlsergey.recommend4me.database.DuckTables.Column
import java.sql.Connection
import java.sql.SQLException
import java.sql.Statement
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(DuckReshaping::class.java)

/**
 * A DUCKDB FILE WHOSE TABLES DIFFER FROM ITS SCRIPT'S ONLY BY COLUMNS ADDED OR TAKEN AWAY, AND BY TABLES TAKEN AWAY,
 * RESHAPED IN PLACE ([DuckDatabase]): its rows kept — of the columns the script keeps —, the new columns null, the
 * tables and the columns the script makes no more dropped. A new kind of data of the rows, or one no longer kept, is
 * never a reason to make the file anew (2026-11-27: the index of the list keeps the predictions of a million works and
 * the marks of every stage of the tasks over the works, made again only in hours; owner, 2026-12-07: the vectors of the
 * descriptions it held no more).
 */
internal object DuckReshaping {

    /**
     * The tables of the [connection]'s database reshaped as the [sql] makes them, where every column of theirs the
     * script keeps it has alike, and every column the script adds may be null — every key and index as the script makes
     * them —: each made anew by the script's own statements of it, its rows of the columns kept copied in, the new
     * columns null; the tables the script makes no more dropped. The tables reshaped and dropped, by their names; none
     * when the tables differ otherwise — the script makes a table the file has not, a column kept is of another type —:
     * the file is then made anew.
     */
    fun reshaped(connection: DuckDBConnection, sql: String): List<String>? {
        val own = DuckTables.columnsOf(connection)
        val shape = shapeOf(own, DuckTables.inMemory(sql) { DuckTables.columnsOf(it) })
        return shape?.takeIf { reshapedAll(connection, it, own, sql) }?.let { it.reshaped.keys.toList() + it.dropped }
    }

    /** The tables made anew of the script's [reshaped] columns, and those the script makes no more ([dropped]). */
    private class Shape(val reshaped: Map<String, List<Column>>, val dropped: List<String>)

    /**
     * Of the tables [own] of the file, those the script makes [wanted] of other columns — every one of theirs the
     * script keeps alike, every one added of no NOT NULL —, and those it makes no more; none when they differ
     * otherwise, or not at all.
     */
    private fun shapeOf(own: Map<String, List<Column>>, wanted: Map<String, List<Column>>): Shape? {
        val reshaped = wanted.filter { (table, columns) -> own[table] != columns }
        val dropped = (own.keys - wanted.keys).sorted()
        val fits =
            own.keys.containsAll(wanted.keys) &&
                reshaped.all { (table, columns) ->
                    val have = own.getValue(table)
                    val named = have.map { it.name }.toSet()
                    columns.all { if (it.name in named) it in have else it.nullable }
                }
        return Shape(reshaped, dropped).takeIf { fits && (reshaped.isNotEmpty() || dropped.isNotEmpty()) }
    }

    /**
     * The tables of the [shape] reshaped and dropped in one transaction — a reshaping failed leaves the file as it was,
     * to be made anew —; whether they are as the script makes them now.
     */
    private fun reshapedAll(
        connection: DuckDBConnection,
        shape: Shape,
        own: Map<String, List<Column>>,
        sql: String,
    ): Boolean {
        connection.autoCommit = false
        try {
            connection.createStatement().use { s ->
                shape.dropped.forEach { s.execute("DROP TABLE $it") }
                shape.reshaped.forEach { (table, columns) -> reshape(connection, s, table, own, columns, sql) }
            }
            val tables = DuckTables.columnsOf(connection)
            val done =
                shape.dropped.none { it in tables } &&
                    shape.reshaped.all { (table, columns) -> tables[table] == columns }
            if (done) connection.commit() else connection.rollback()
            return done
        } catch (failed: SQLException) {
            log.warn("The tables {} not reshaped: {}", shape.reshaped.keys + shape.dropped, failed.message)
            connection.rollback()
            return false
        } finally {
            connection.autoCommit = true
        }
    }

    /**
     * The [table] made anew by the statements of the [sql] of it, its rows of the columns it had ([own]) the script
     * keeps ([columns]) copied in.
     */
    private fun reshape(
        connection: Connection,
        s: Statement,
        table: String,
        own: Map<String, List<Column>>,
        columns: List<Column>,
        sql: String,
    ) {
        val names = columns.map { it.name }.toSet()
        val kept = own.getValue(table).filter { it.name in names }.joinToString(", ") { it.name }
        indexesOf(connection, table).forEach { s.execute("DROP INDEX $it") }
        s.execute("ALTER TABLE $table RENAME TO ${table}$FORMER")
        DuckTables.statements(sql).filter { tableOf(it) == table }.forEach(s::execute)
        s.execute("INSERT INTO $table ($kept) SELECT $kept FROM ${table}$FORMER")
        s.execute("DROP TABLE ${table}$FORMER")
    }

    /** The names of the indexes of the [table]. */
    private fun indexesOf(connection: Connection, table: String): List<String> =
        connection.prepareStatement(INDEXES).use { s ->
            s.setString(1, table)
            s.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }

    /** The table a statement makes — itself, or an index of it —; none of another statement. */
    private fun tableOf(statement: String): String? = MAKES.find(statement)?.groupValues?.get(1)

    private const val INDEXES = "SELECT index_name FROM duckdb_indexes() WHERE schema_name = 'main' AND table_name = ?"

    /** A statement making a table, or an index of one: the table's name. */
    private val MAKES =
        Regex("^CREATE\\s+(?:TABLE|(?:UNIQUE\\s+)?INDEX\\s+\\w+\\s+ON)\\s+(\\w+)", RegexOption.IGNORE_CASE)

    /** What a table being reshaped is named while its rows are copied. */
    private const val FORMER = "_former"
}
