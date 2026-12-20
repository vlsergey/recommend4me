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
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context
import org.junit.jupiter.api.io.TempDir

/**
 * The user's answers on the characters and the pairings kept by the entries of the catalogues, the words of the
 * original characters and the names typed, moved by the migration (V87) to the numbers of the normalized characters: an
 * entry of the catalogue no character is of given one of its own, a name of none a character of that name; of a work
 * answered on both, the newest standing, the marks with their answer; a pairing of no two characters left as it was.
 */
class CharacterAnswersNumberedTest {
    @TempDir lateinit var folder: Path

    private fun migrated(c: Connection) =
        V87__character_answers_numbered()
            .migrate(
                object : Context {
                    override fun getConfiguration(): Configuration = error("not read")

                    override fun getConnection(): Connection = c
                }
            )

    @Test
    fun `the answers on the characters and the pairings are of the numbers of the characters`() {
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { dictionaries ->
            val works = WorkRepository(dictionaries.dsl)
            val now = Instant.now()
            val one = works.of(ItemKey("site", 1), now)
            val two = works.of(ItemKey("site", 2), now)
            dictionaries.dsl.connectionResult { c ->
                c.createStatement().use { s ->
                    s.execute("INSERT INTO normalized_character (id, name) VALUES (10, NULL), (11, 'Neville')")
                    s.execute("INSERT INTO character_entry (source, entry, normalized) VALUES ('wikidata', 'Q10', 10)")
                    legacyMarks(s)
                    s.execute("INSERT INTO normalized_tag (id, name) VALUES (500, 'brave')")
                    // The work one answered on the entry before, and on its character since: the newer stands
                    answer(s, one, "characters", "wikidata:Q10", "2026-11-10")
                    answer(s, one, "characters", "10", "2026-11-20", added = false)
                    // The work two answered on the entry since, a mark on it: the answer and its mark moved
                    answer(s, two, "characters", "wikidata:Q10", "2026-11-20")
                    answer(s, two, "characters", "10", "2026-11-01", added = false)
                    s.execute(
                        "INSERT INTO work_character_mark VALUES " +
                            "($two, 'characters', 'wikidata:Q10', 500, NULL, CURRENT_TIMESTAMP)"
                    )
                    // A name typed in another case, an entry of no character, a name of no character
                    answer(s, one, "characters", "neville", "2026-11-10")
                    answer(s, one, "secondary-characters", "wikidata:Q99", "2026-11-10")
                    answer(s, two, "characters", "someone new", "2026-11-10", name = "Someone New")
                    answer(s, one, "pairings", "pair:oc:female|wikidata:Q10", "2026-11-10")
                    answer(s, one, "pairings", "pair:alone", "2026-11-10")
                    s.execute(
                        "INSERT INTO work_facet_unknown VALUES " +
                            "($two, 'pairings', 'pair:wikidata:Q10|neville', CURRENT_TIMESTAMP)"
                    )
                }
                migrated(c)
                val made = rows(c, "SELECT entry, normalized FROM character_entry WHERE entry = 'Q99'").single()
                val named = rows(c, "SELECT name, id FROM normalized_character WHERE name = 'Someone New'").single()
                assertEquals(
                    setOf(
                        listOf("$one", "characters", "10", "false"),
                        listOf("$two", "characters", "10", "true"),
                        listOf("$one", "characters", "11", "true"),
                        listOf("$one", "secondary-characters", made[1], "true"),
                        listOf("$two", "characters", named[1], "true"),
                        listOf("$one", "pairings", "1|10", "true"),
                        listOf("$one", "pairings", "pair:alone", "true"),
                    ),
                    rows(c, "SELECT work, facet, value_key, added FROM work_facet_correction").toSet(),
                )
                assertEquals(
                    listOf(listOf("$two", "10", "500")),
                    rows(c, "SELECT work, value_key, tag FROM work_character_mark"),
                )
                assertEquals(listOf(listOf("10|11")), rows(c, "SELECT value_key FROM work_facet_unknown"))
            }
        }
    }

    /** Every row of the [sql], its columns as text. */
    private fun rows(c: Connection, sql: String): List<List<String>> =
        c.createStatement().use { s ->
            s.executeQuery(sql).use { r ->
                buildList { while (r.next()) add((1..r.metaData.columnCount).map { "${r.getObject(it)}" }) }
            }
        }

    private fun answer(
        s: Statement,
        work: Long,
        facet: String,
        value: String,
        day: String,
        added: Boolean = true,
        name: String? = null,
    ) =
        s.execute(
            "INSERT INTO work_facet_correction (work, facet, value_key, added, name, corrected_at) VALUES " +
                "($work, '$facet', '$value', $added, ${name?.let { "'$it'" } ?: "NULL"}, " +
                "TIMESTAMP WITH TIME ZONE '$day 00:00:00+00')"
        )
}
