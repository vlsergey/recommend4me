package io.github.vlsergey.recommend4me.database

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * A file of DuckDB of an older storage version than the library makes is copied into one of the library's as it is
 * opened: its rows kept, its indexes, and the rows deleted that it kept gone.
 */
class DuckStorageTest {

    @Test
    fun `a file of an older storage version is copied into one of the library's, the rows it deleted gone`(
        @TempDir dir: Path
    ) {
        val file = dir.resolve("old.duckdb")
        val sql = javaClass.classLoader.getResource(SCRIPT)!!.readText()
        DriverManager.getConnection("jdbc:duckdb:").use { c ->
            c.createStatement().use { s ->
                s.execute("ATTACH '${file.toAbsolutePath()}' AS old (STORAGE_VERSION 'v1.0.0')")
                s.execute("USE old")
                DuckTables.run(c, sql)
                s.execute("INSERT INTO item_vector SELECT 'k' || i, ($BLOB)::BLOB FROM range($ROWS) t(i)")
                s.execute("CHECKPOINT")
                // Two rows of every three deleted, scattered, and written again: the older version keeps them
                s.execute("DELETE FROM item_vector WHERE hash(item_key) % 3 <> 0")
                s.execute(
                    "INSERT INTO item_vector SELECT 'k' || i, ($BLOB)::BLOB FROM range($ROWS) t(i) " +
                        "WHERE hash('k' || i) % 3 <> 0"
                )
                s.execute("CHECKPOINT")
                s.execute("USE memory")
                s.execute("DETACH old")
            }
        }
        val before = Files.size(file)
        DuckDatabase("test/storage", file, SCRIPT, "1GB", refused = false).use { db ->
            assertEquals(
                "v2.0.0+",
                db.dsl.fetchValue(
                    "SELECT tags['storage_version'] FROM duckdb_databases() WHERE database_name = current_database()"
                ),
            )
            assertEquals(ROWS.toLong(), db.dsl.fetchValue("SELECT count(DISTINCT item_key) FROM item_vector"))
            assertEquals(ROWS.toLong(), db.dsl.fetchValue("SELECT count(*) FROM item_vector"))
            assertEquals(DuckTables.ofScript(sql), db.connection().use { DuckTables.of(it) })
        }
        assertTrue(Files.size(file) < before, "${Files.size(file)} of $before")
    }

    private companion object {
        const val SCRIPT = "database/storage.sql"
        const val ROWS = 60_000

        /** A row's bytes as a vector's are: a kilobyte that does not compress. */
        val BLOB = (0 until 31).joinToString(" || ") { "md5(i::VARCHAR || '$it')" }
    }
}
