package db.source

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.part.PartCounts
import io.github.vlsergey.recommend4me.part.PartStore
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.Flyway

/**
 * A source's file of the time a work's kept texts were counted of the chapters kept alone, migrated: the counts of a
 * work a chapter on the site of has no text kept gone, those of a whole work kept
 * ([V52__item_text_counts_of_whole_works]).
 */
class ItemTextCountsOfWholeWorksTest {

    @Test
    fun `the counts of a work of a chapter with no text gone, of a whole work kept`() {
        val folder = Files.createTempDirectory("text-whole")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("51").load().migrate()
        DriverManager.getConnection(url, "sa", "").use { c ->
            c.createStatement().use { s ->
                listOf("whole", "partial").forEach {
                    s.execute(
                        "INSERT INTO item (site_id, url, title, version, updated_at, first_seen_at, text_words, " +
                            "text_chars, text_letters_1) VALUES ('$it', 'u', 't', '', NOW(), NOW(), 20, 100, 80)"
                    )
                }
                fun id(site: String) =
                    s.executeQuery("SELECT internal_id FROM item WHERE site_id = '$site'").use {
                        it.next()
                        it.getLong(1)
                    }
                val whole = id("whole")
                val partial = id("partial")
                s.execute("INSERT INTO part (item_id, part_id, position, content_hash) VALUES ($whole, 'c1', 0, 'h1')")
                s.execute(
                    "INSERT INTO part (item_id, part_id, position, content_hash) VALUES ($partial, 'c1', 0, 'h1')"
                )
                // A chapter on the site not read — a paid one —, and one taken off the site, of no text either
                s.execute("INSERT INTO part (item_id, part_id, position) VALUES ($partial, 'c2', 1)")
                s.execute("INSERT INTO part (item_id, part_id, position, taken_off_at) VALUES ($whole, 'c0', 2, NOW())")
            }
        }
        PartStore(folder, whenAsked = false).use { store ->
            Database("test/source", file, "source").use { db ->
                val whole = db.dsl.fetchValue("SELECT internal_id FROM item WHERE site_id = 'whole'") as Long
                val partial = db.dsl.fetchValue("SELECT internal_id FROM item WHERE site_id = 'partial'") as Long
                assertEquals(mapOf(whole to (20.0 to 100.0)), PartCounts(db.dsl, store).counted(listOf(whole, partial)))
            }
        }
    }
}
