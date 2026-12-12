package db.source

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.part.PartStore
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.Flyway

/**
 * A source's file of the time the HTML of its pages was kept in it, gzipped, migrated ([V61__pages_out_of_database],
 * V62): every page's HTML in the store of the parts by its address, as it was, the page's row kept, its column of the
 * HTML gone.
 */
class PagesOutOfDatabaseTest {

    @Test
    fun `the pages' HTML moved to the store of the parts`() {
        val folder = Files.createTempDirectory("pages-out")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("52").load().migrate()
        DriverManager.getConnection(url, "sa", "").use { c ->
            c.prepareStatement(
                    "INSERT INTO captured_page (url, item_id, captured_at, parser_version, html) " +
                        "VALUES (?, NULL, NOW(), 3, ?)"
                )
                .use { s ->
                    PAGES.forEach { (address, html) ->
                        s.setString(1, address)
                        s.setBytes(2, GzippedPages.gzip(html))
                        s.executeUpdate()
                    }
                }
        }
        PartStore(folder, whenAsked = false).use { parts ->
            val code =
                listOf(
                    V53__texts_not_encoded_dropped(parts, emptySet()),
                    V58__reviews_out_of_database(lazyOf(parts.reviews)),
                    V60__reviews_into_parts(lazyOf(parts.reviews), folder),
                    V61__pages_out_of_database(lazyOf(parts.pages)),
                )
            Database("test/source", file, "source", code = code).use { db ->
                PAGES.forEach { (address, html) -> assertEquals(html, parts.pages.of(address)) }
                assertEquals(
                    PAGES.keys,
                    db.dsl.fetch("SELECT url FROM captured_page").map { it.get(0, String::class.java) }.toSet(),
                )
                val columns =
                    "SELECT COUNT(*) FROM information_schema.columns " +
                        "WHERE table_name = 'CAPTURED_PAGE' AND column_name = 'HTML'"
                assertEquals(0, (db.dsl.fetchValue(columns) as Number).toInt(), "the column of the HTML gone")
            }
        }
    }

    private companion object {
        val PAGES =
            mapOf(
                "https://site/work/1" to "<html><body>Один — ünïcode</body></html>",
                "https://site/work/2" to "<html><body>two</body></html>",
            )
    }
}
