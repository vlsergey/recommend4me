package db.dictionaries

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.sql.Connection
import java.sql.Statement
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context
import org.junit.jupiter.api.io.TempDir

/**
 * The characters V88 merged by what they are based on parted by the migration (V89) as the backup taken before V88 has
 * them: Superman, Captain America and Amalgam's Super-Soldier made one character are three again, each of its number
 * and its name, an entry new since the backup given a character of its own; the answers on them — a ✓ with its mark, a
 * pairing, a "?" — back on the characters they were given to; an answer given since the merging kept as it is. A file
 * V88 ran on with no backup before it fails.
 */
class CharacterVersionsPartedTest {
    @TempDir lateinit var data: Path

    private fun migrated(c: Connection) =
        V89__character_versions_parted(data)
            .migrate(
                object : Context {
                    override fun getConfiguration(): Configuration = error("not read")

                    override fun getConnection(): Connection = c
                }
            )

    @Test
    fun `the characters merged since the backup are parted as it has them, the answers with them`() {
        val works = backedUp()
        val (one, two, three) = works
        Database("dictionaries", data.resolve("dictionaries"), "dictionaries").use { now ->
            now.dsl.connectionResult { c ->
                c.createStatement().use { s ->
                    // Merged into Superman: the entries, the answers on Captain America with its mark and its pairing
                    s.execute("INSERT INTO normalized_character (id, name) VALUES (10, 'Superman'), (13, 'Bucky')")
                    entries(
                        s,
                        "('wikidata', 'Q79015', 10), ('wikidata', 'Q190679', 10), " +
                            "('wikidata', 'Q3977627', 10), ('wikidata', 'Q57394096', 10), ('wikidata', 'Q1', 13)",
                    )
                    answer(s, one, "characters", "10", "2026-12-01")
                    answer(s, two, "characters", "10", "2026-12-02")
                    answer(s, two, "pairings", "10|13", "2026-12-02")
                    s.execute(
                        "INSERT INTO work_character_mark VALUES " +
                            "($two, 'characters', '10', 500, NULL, CURRENT_TIMESTAMP)"
                    )
                    s.execute(
                        "INSERT INTO work_facet_unknown VALUES ($one, 'secondary-characters', '10', " +
                            "TIMESTAMP WITH TIME ZONE '2026-12-03 00:00:00+00')"
                    )
                    // Given on the character merged, after the merging: kept as it is
                    answer(s, three, "characters", "10", "2026-12-20")
                    ran(s, "2026-12-10 20:04:19")
                }
                migrated(c)
                val entries = rows(c, "SELECT entry, normalized FROM character_entry").associate { it[0] to it[1] }
                assertEquals("10", entries["Q79015"])
                assertEquals("11", entries["Q190679"])
                assertEquals("12", entries["Q3977627"])
                assertTrue(entries["Q57394096"] !in setOf("10", "11", "12", "13"), "$entries")
                assertEquals(
                    setOf(listOf("10", "Superman"), listOf("11", "Captain America"), listOf("12", "null")),
                    rows(c, "SELECT id, name FROM normalized_character WHERE id IN (10, 11, 12)").toSet(),
                )
                assertEquals(
                    setOf(
                        listOf("$one", "characters", "10"),
                        listOf("$two", "characters", "11"),
                        listOf("$two", "pairings", "11|13"),
                        listOf("$three", "characters", "10"),
                    ),
                    rows(c, "SELECT work, facet, value_key FROM work_facet_correction").toSet(),
                )
                assertEquals(
                    listOf(listOf("$two", "11", "500")),
                    rows(c, "SELECT work, value_key, tag FROM work_character_mark"),
                )
                assertEquals(listOf(listOf("12")), rows(c, "SELECT value_key FROM work_facet_unknown"))
            }
        }
    }

    @Test
    fun `a file V88 ran on with no backup before it fails`() {
        Database("dictionaries", data.resolve("dictionaries"), "dictionaries").use { now ->
            now.dsl.connectionResult { c ->
                c.createStatement().use { ran(it, "2026-12-10 20:04:19") }
                assertFailsWith<IllegalStateException> { migrated(c) }
            }
        }
    }

    /**
     * The backup a start took before V88: Superman, Captain America and the Super-Soldier three characters, a ✓ on
     * Captain America with its mark and in a pairing, a "?" on the Super-Soldier. The works one, two and three.
     */
    private fun backedUp(): List<Long> {
        val folder = data.resolve("backups/backup-20261210-200354.tmp")
        return Database("dictionaries", folder.resolve("dictionaries"), "dictionaries")
            .use { before ->
                val works = WorkRepository(before.dsl)
                val now = Instant.now()
                val made = (1..3).map { works.of(ItemKey("site", it.toLong()), now) }
                val (one, two) = made
                before.dsl.connectionResult { c ->
                    c.createStatement().use { s ->
                        s.execute(
                            "INSERT INTO normalized_character (id, name) VALUES " +
                                "(10, 'Superman'), (11, 'Captain America'), (12, NULL), (13, 'Bucky')"
                        )
                        legacyMarks(s)
                        s.execute("INSERT INTO normalized_tag (id, name) VALUES (500, 'brave')")
                        entries(
                            s,
                            "('wikidata', 'Q79015', 10), ('wikidata', 'Q190679', 11), " +
                                "('wikidata', 'Q3977627', 12), ('wikidata', 'Q1', 13)",
                        )
                        answer(s, one, "characters", "10", "2026-12-01")
                        answer(s, two, "characters", "11", "2026-12-02")
                        answer(s, two, "pairings", "11|13", "2026-12-02")
                        s.execute(
                            "INSERT INTO work_character_mark VALUES " +
                                "($two, 'characters', '11', 500, NULL, CURRENT_TIMESTAMP)"
                        )
                        s.execute(
                            "INSERT INTO work_facet_unknown VALUES ($one, 'secondary-characters', '12', " +
                                "TIMESTAMP WITH TIME ZONE '2026-12-03 00:00:00+00')"
                        )
                    }
                }
                made
            }
            .also { made ->
                // The works and the tag of the dictionaries now, as they were
                Database("dictionaries", data.resolve("dictionaries"), "dictionaries").use { now ->
                    val works = WorkRepository(now.dsl)
                    made.indices.forEach { works.of(ItemKey("site", it + 1L), Instant.now()) }
                    now.dsl.connectionResult { c ->
                        c.createStatement().use {
                            legacyMarks(it)
                            it.execute("INSERT INTO normalized_tag (id, name) VALUES (500, 'brave')")
                        }
                    }
                }
            }
    }

    /** V88 written in the history of the file as run at the moment [at]. */
    private fun ran(s: Statement, at: String) =
        s.execute(
            "INSERT INTO \"flyway_schema_history\" (\"installed_rank\", \"version\", \"description\", \"type\", " +
                "\"script\", \"installed_by\", \"installed_on\", \"execution_time\", \"success\") " +
                "SELECT MAX(\"installed_rank\") + 1, '88', 'character versions', 'SQL', " +
                "'V88__character_versions.sql', " +
                "'sa', TIMESTAMP '$at', 0, TRUE FROM \"flyway_schema_history\""
        )

    private fun entries(s: Statement, values: String) =
        s.execute("INSERT INTO character_entry (source, entry, normalized) VALUES $values")

    /** Every row of the [sql], its columns as text. */
    private fun rows(c: Connection, sql: String): List<List<String>> =
        c.createStatement().use { s ->
            s.executeQuery(sql).use { r ->
                buildList { while (r.next()) add((1..r.metaData.columnCount).map { "${r.getObject(it)}" }) }
            }
        }

    private fun answer(s: Statement, work: Long, facet: String, value: String, day: String) =
        s.execute(
            "INSERT INTO work_facet_correction (work, facet, value_key, added, name, corrected_at) VALUES " +
                "($work, '$facet', '$value', TRUE, NULL, TIMESTAMP WITH TIME ZONE '$day 00:00:00+00')"
        )
}
