package db.dictionaries

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context
import org.junit.jupiter.api.io.TempDir

/**
 * The user's answers on a universe merged away before a merge moved them, moved by the migration (V64) to the universe
 * the sites' fandoms of their works are bound to now: of a work answered on both, the newest standing; a universe gone
 * whose works are of two universes now left as it was.
 */
class AnswersOnMergedUniversesMovedTest {
    @TempDir lateinit var folder: Path

    /** A source's file of what the migration reads of it: every item's fandoms. */
    private fun source(id: String, fandoms: List<Pair<Long, String>>) =
        folder.resolve(id).resolve("source").also { file ->
            DriverManager.getConnection("jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}", "sa", "")
                .use { c ->
                    c.createStatement().use { s ->
                        s.execute("CREATE TABLE item_facet (item_id BIGINT, facet VARCHAR, value_key VARCHAR)")
                        fandoms.forEach { (item, key) ->
                            s.execute("INSERT INTO item_facet VALUES ($item, 'fandom', '$key')")
                        }
                    }
                }
        }

    private fun migrated(c: Connection, sources: List<FandomSourceFile>) =
        V64__answers_on_merged_universes_moved(sources)
            .migrate(
                object : Context {
                    override fun getConfiguration(): Configuration = error("not read")

                    override fun getConnection(): Connection = c
                }
            )

    @Test
    fun `the answers on a universe gone moved to the one its works' fandoms are bound to, the newest standing`() {
        val ficbook = source("ficbook", listOf(1L to "ladybug", 2L to "ladybug", 4L to "wars", 5L to "trek"))
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { dictionaries ->
            val works = WorkRepository(dictionaries.dsl)
            val now = Instant.now()
            val one = works.of(ItemKey("ficbook", 1), now)
            val two = works.of(ItemKey("ficbook", 2), now)
            val three = works.of(ItemKey("ficbook", 3), now)
            val four = works.of(ItemKey("ficbook", 4), now)
            val five = works.of(ItemKey("ficbook", 5), now)
            dictionaries.dsl.connectionResult { c ->
                c.createStatement().use { s ->
                    s.execute("INSERT INTO fandom (id, made_at) VALUES (8065, CURRENT_TIMESTAMP)")
                    s.execute("INSERT INTO fandom (id, made_at) VALUES (8066, CURRENT_TIMESTAMP)")
                    s.execute("INSERT INTO fandom (id, made_at) VALUES (8067, CURRENT_TIMESTAMP)")
                    listOf("ladybug" to 8065, "wars" to 8066, "trek" to 8067).forEach { (key, fandom) ->
                        s.execute(
                            "INSERT INTO fandom_site (source, site_key, fandom, bound_at, works) " +
                                "VALUES ('ficbook', '$key', $fandom, CURRENT_TIMESTAMP, 1)"
                        )
                    }
                    // 4131 merged into 8065 before a merge moved the answers: of the works one and two, and three of
                    // no fandom; the work two answered on 8065 since, the work one before
                    answer(s, one, "4131", "2026-11-10")
                    answer(s, one, "8065", "2026-11-01", added = false)
                    answer(s, two, "4131", "2026-11-10")
                    answer(s, two, "8065", "2026-11-20", added = false)
                    answer(s, three, "4131", "2026-11-10")
                    s.execute("INSERT INTO work_facet_unknown VALUES ($three, 'universe', '4131', CURRENT_TIMESTAMP)")
                    // 3086 of works of two universes now: left
                    answer(s, four, "3086", "2026-11-10")
                    answer(s, five, "3086", "2026-11-10")
                }
                migrated(c, listOf(FandomSourceFile("ficbook", ficbook, "fandom")))
                val answers = HashMap<Pair<Long, String>, Boolean>()
                c.createStatement().use { s ->
                    s.executeQuery("SELECT work, value_key, added FROM work_facet_correction").use { r ->
                        while (r.next()) answers[r.getLong(1) to r.getString(2)] = r.getBoolean(3)
                    }
                }
                assertEquals(
                    mapOf(
                        (one to "8065") to true,
                        (two to "8065") to false,
                        (three to "8065") to true,
                        (four to "3086") to true,
                        (five to "3086") to true,
                    ),
                    answers,
                )
                val unknown =
                    c.createStatement().use { s ->
                        s.executeQuery("SELECT value_key FROM work_facet_unknown").use { r ->
                            r.next()
                            r.getString(1)
                        }
                    }
                assertEquals("8065", unknown)
            }
        }
    }

    private fun answer(s: java.sql.Statement, work: Long, value: String, day: String, added: Boolean = true) =
        s.execute(
            "INSERT INTO work_facet_correction (work, facet, value_key, added, corrected_at) " +
                "VALUES ($work, 'universe', '$value', $added, TIMESTAMP WITH TIME ZONE '$day 00:00:00+00')"
        )
}
