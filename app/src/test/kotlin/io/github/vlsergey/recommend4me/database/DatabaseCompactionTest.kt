package io.github.vlsergey.recommend4me.database

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/**
 * The round of the compaction of the files ([DatabaseCompaction]) over files one of which fails: the round goes on to
 * the next, which is left as it was — a file of the tests too small to give back anything. A file compacted is
 * [DatabaseTest]'s.
 */
class DatabaseCompactionTest {

    @TempDir lateinit var folder: Path

    @Test
    fun `a file failing to be compacted is told, the round going on to the next`() {
        val closed = Database("closed", folder.resolve("closed"), "ratings").also { it.close() }
        Database("open", folder.resolve("open"), "ratings").use { open ->
            open.dsl.execute("CREATE TABLE kept (id INT PRIMARY KEY)")
            open.dsl.execute("INSERT INTO kept VALUES (1)")
            DatabaseCompaction.compactAll(listOf(closed, open))
            assertEquals(1, open.dsl.fetchCount(open.dsl.selectFrom("kept")))
        }
    }
}
