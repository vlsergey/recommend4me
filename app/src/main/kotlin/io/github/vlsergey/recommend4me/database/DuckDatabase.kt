package io.github.vlsergey.recommend4me.database

import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.util.Properties
import org.duckdb.DuckDBConnection
import org.jooq.ConnectionProvider
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.conf.Settings
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(DuckDatabase::class.java)

/**
 * A DUCKDB FILE OF THE APPLICATION (owner, 2026-11-22: "let us move to DuckDB"): a store of columns, for a table
 * written whole and read by the columns of a filter and a sort, no index kept — of what is made again of the rest,
 * never the only copy of the user's word. Made by its one [script] (a resource) as it is new; of tables differing only
 * by columns the script adds, of no NOT NULL, or takes away, and by tables it makes no more, reshaped in place, their
 * rows kept ([DuckReshaping]); made anew, empty, as its tables — their columns, keys and indexes — are other than the
 * script makes otherwise: what it holds is made again by the work that wrote it; of another storage version than the
 * library makes a new file of, copied into one of it ([DuckStorage]), whose checkpoints vacuum the rows deleted. Opened
 * once and held open till the end; every use a connection of its own made of the one it opened
 * ([DuckDBConnection.duplicate]), and — of a file [refused] to a computation that reads nothing of a database — none on
 * such a computation ([DatabaseRefused]): the index of the list is read by them, as its Lucene index was. Of the
 * memory, at most [memory].
 */
class DuckDatabase(
    /** What the file is named by where it is listed: "<type>/list", "<type>/work_duplicates". */
    val name: String,
    private val file: Path,
    private val script: String,
    memory: String,
    private val refused: Boolean = true,
    /** The columns named anew since a version before, renamed in a file of it as it is opened ([DuckRenames]). */
    private val renames: List<DuckRename> = emptyList(),
    /** What a file of a version before keeps brought to what this one keeps, after the renames ([DuckMigration]). */
    private val migrations: List<DuckMigration> = emptyList(),
    /** Opened as a connection is first asked of it, not at once: the files of the tests' content types. */
    whenAsked: Boolean = false,
) : AutoCloseable {

    private val config = Properties().apply { setProperty("memory_limit", memory) }

    private val opened = lazy { opened() }

    private val base: DuckDBConnection
        get() = opened.value

    init {
        if (!whenAsked) opened.value
    }

    /** The DSL of the file: of the dialect of DuckDB, no schema named — the file has its own. */
    val dsl: DSLContext =
        DSL.using(
            object : ConnectionProvider {
                override fun acquire(): Connection = connection()

                override fun release(connection: Connection) = connection.close()
            },
            SQLDialect.DUCKDB,
            SETTINGS,
        )

    /**
     * The [block] in one transaction of a connection of its own — with the DSL of it, and the connection for an
     * appender of many rows ([DuckDBConnection.createAppender]) —, committed as it ends, taken back as it fails.
     */
    fun <T> transaction(block: (DuckDBConnection, DSLContext) -> T): T {
        connection().use { c ->
            c.autoCommit = false
            var committed = false
            try {
                val out = block(c, dslOf(c))
                c.commit()
                committed = true
                return out
            } finally {
                if (!committed) c.rollback()
            }
        }
    }

    /** A connection of its own, the caller's to close: of the transactions it keeps open itself. */
    fun connection(): DuckDBConnection {
        if (refused) DatabaseRefused.check()
        return base.duplicate() as DuckDBConnection
    }

    /** A DSL of the [connection], of the dialect of DuckDB, no schema named. */
    fun dslOf(connection: Connection): DSLContext = DSL.using(connection, SQLDialect.DUCKDB, SETTINGS)

    override fun close() {
        if (opened.isInitialized()) base.close()
    }

    /**
     * The file opened — made by the script when new; of tables differing only by columns it adds or takes away and
     * tables it makes no more, reshaped in place ([DuckReshaping.reshaped]); of other tables than it makes, made anew;
     * of another storage version, copied into one of the library's ([DuckStorage]).
     */
    private fun opened(): DuckDBConnection {
        Files.createDirectories(file.toAbsolutePath().parent)
        val sql = javaClass.classLoader.getResource(script)?.readText() ?: error("No script $script")
        var empty = !Files.exists(file)
        var connection = connect()
        val wanted = DuckTables.ofScript(sql)
        if (!empty) {
            val renamed = DuckRenames.done(connection, renames, name)
            if (renamed.isNotEmpty())
                log.info("{}: the columns of {} named anew, their rows kept: {}", name, file, renamed)
            migrations.forEach { it.migrate(connection, name) }
        }
        if (!empty && DuckTables.of(connection) != wanted) {
            val reshaped = DuckReshaping.reshaped(connection, sql)
            if (reshaped != null && DuckTables.of(connection) == wanted)
                log.info(
                    "{}: the tables {} of {} reshaped as {} makes them, their rows kept",
                    name,
                    reshaped,
                    file,
                    script,
                )
            else {
                log.info("{}: the tables of {} are other than {} makes: the file made anew, empty", name, file, script)
                connection.close()
                Files.delete(file)
                Files.deleteIfExists(Path.of("$file.wal"))
                connection = connect()
                empty = true
            }
        }
        if (empty) DuckTables.run(connection, sql)
        else if (DuckStorage.other(connection, file)) {
            DuckStorage.copy(connection, file, name)
            connection = connect()
        }
        return connection
    }

    private fun connect(): DuckDBConnection =
        DriverManager.getConnection("jdbc:duckdb:${file.toAbsolutePath()}", config) as DuckDBConnection

    private companion object {
        /** No schema named: the file has its own. */
        private val SETTINGS: Settings = Settings().withRenderSchema(false)
    }
}
