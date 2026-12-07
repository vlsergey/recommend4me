package io.github.vlsergey.recommend4me.database

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.sql.Connection
import java.sql.Statement
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(DuckStorage::class.java)

/**
 * A DUCKDB FILE OF ANOTHER STORAGE VERSION THAN THE LIBRARY MAKES A NEW ONE OF, COPIED INTO A FILE OF THAT ONE
 * ([DuckDatabase]): the way DuckDB gives to bring a file to another version and to compact it (`COPY FROM DATABASE`),
 * the rows of every table copied a portion at a time, the file replaced by the copy as it is whole. A file of the
 * version of storage of DuckDB 2.0 has the rows deleted from its tables vacuumed by every checkpoint, of the tables of
 * an index too (owner, 2026-12-07: "a standard mechanism of compaction"); of an older one, a table of an index never is
 * — the index of the list of the books held 16 GiB, three rows of every four of its tables deleted and kept.
 */
internal object DuckStorage {

    /** Whether the [connection]'s file is of another storage version than a new file of the library is. */
    fun other(connection: Connection, file: Path): Boolean {
        val made = Path.of("$file$PROBE")
        Files.deleteIfExists(made)
        try {
            connection.createStatement().use { s ->
                s.execute("ATTACH '${made.toAbsolutePath()}' AS $PROBE_NAME")
                try {
                    return versionOf(s, current(s)) != versionOf(s, PROBE_NAME)
                } finally {
                    s.execute("DETACH $PROBE_NAME")
                }
            }
        } finally {
            Files.deleteIfExists(made)
        }
    }

    /**
     * The [connection]'s [file] copied into one of the version of storage the library makes, its schema first, then the
     * rows of every table a portion at a time, its progress told in the log; the file replaced by the copy, the
     * connection closed. A copy broken off is begun again: the file is replaced only by a whole one.
     */
    fun copy(connection: Connection, file: Path, name: String) {
        val copy = Path.of("$file$COPY")
        Files.deleteIfExists(copy)
        val started = System.currentTimeMillis()
        connection.createStatement().use { s ->
            val own = current(s)
            val from = versionOf(s, own)
            s.execute("ATTACH '${copy.toAbsolutePath()}' AS $COPY_NAME")
            s.execute("COPY FROM DATABASE $own TO $COPY_NAME (SCHEMA)")
            val tables = rowsOf(s, own)
            val progress = LoggedProgress(log, "$name: the rows of $file copied", tables.values.sum())
            tables.forEach { (table, rows) -> copyRows(s, own, table, rows, progress) }
            progress.ended()
            val to = versionOf(s, COPY_NAME)
            s.execute("DETACH $COPY_NAME")
            log.info(
                "{}: {} of storage {} copied into one of {} in {} s",
                name,
                file,
                from,
                to,
                (System.currentTimeMillis() - started) / MILLIS_IN_SECOND,
            )
        }
        connection.close()
        val before = Files.size(file)
        Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        Files.deleteIfExists(Path.of("$file.wal"))
        log.info("{}: {} of {} MB now {} MB", name, file, before / BYTES_IN_MB, Files.size(file) / BYTES_IN_MB)
    }

    /** The rows of the [table] of the database [own] copied, [rows] of its row ids, a portion of them at a time. */
    private fun copyRows(s: Statement, own: String, table: String, rows: Long, progress: LoggedProgress) {
        var from = 0L
        while (from < rows) {
            val until = minOf(rows, from + PORTION)
            s.execute(
                "INSERT INTO $COPY_NAME.main.$table SELECT * FROM $own.main.$table " +
                    "WHERE rowid >= $from AND rowid < $until"
            )
            progress.advance(until - from)
            from = until
        }
    }

    /** Of every table of the database [own], its name and how many row ids it has given: its last one and one. */
    private fun rowsOf(s: Statement, own: String): Map<String, Long> =
        tablesOf(s, own).associateWith { table ->
            s.executeQuery("SELECT coalesce(max(rowid) + 1, 0) FROM $own.main.$table").use {
                it.next()
                it.getLong(1)
            }
        }

    private fun tablesOf(s: Statement, own: String): List<String> =
        s.executeQuery(
                "SELECT table_name FROM duckdb_tables() WHERE database_name = '$own' AND schema_name = 'main' " +
                    "ORDER BY table_name"
            )
            .use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }

    /** The name of the database the connection is of. */
    private fun current(s: Statement): String =
        s.executeQuery("SELECT current_database()").use {
            it.next()
            it.getString(1)
        }

    /** The storage version of the database [name], as DuckDB tags it ("v2.0.0+"). */
    private fun versionOf(s: Statement, name: String): String? =
        s.executeQuery("SELECT tags['storage_version'] FROM duckdb_databases() WHERE database_name = '$name'").use {
            if (it.next()) it.getString(1) else null
        }

    /** The rows copied in one statement, by their row ids. */
    private const val PORTION = 1_000_000L

    /** What the file a new one is made of to tell the library's storage version is named by, beside the file. */
    private const val PROBE = ".probe"
    private const val PROBE_NAME = "storage_probe"

    /** What the copy is named by beside the file till it replaces it. */
    private const val COPY = ".copy"
    private const val COPY_NAME = "storage_copy"

    private const val MILLIS_IN_SECOND = 1000L
    private const val BYTES_IN_MB = 1_000_000L
}
