package db.source

import io.github.vlsergey.recommend4me.TwoSitesPlugins.Alpha
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CapturedPageRepository
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.scenario.site.TestSource
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.Statement
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated

/** A saved page gets its keys from the site's view of its original address, HTML and time, without another capture. */
@Isolated
class CapturedPageKeysFilledTest {
    private fun previous(file: Path, populate: (Statement) -> Unit) {
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("92").load().migrate()
        DriverManager.getConnection(url, "sa", "").use { c -> c.createStatement().use(populate) }
    }

    @Test
    fun `a whole portion of missing HTML does not hide the next readable page`(@TempDir folder: Path) {
        val file = folder.resolve("source")
        previous(file) { s ->
            s.executeUpdate(
                "INSERT INTO captured_page (url, captured_at, read_at) " +
                    "SELECT 'https://test.example/missing/' || x, NOW(), NOW() FROM SYSTEM_RANGE(1, 256)"
            )
            s.executeUpdate(
                "INSERT INTO captured_page (url, captured_at, read_at) VALUES " +
                    "('https://test.example/unread', NOW(), NULL), " +
                    "('https://test.example/unknown', NOW(), NOW()), " +
                    "('$ADDRESS', TIMESTAMP WITH TIME ZONE '2026-12-20 09:00:00+01', NOW())"
            )
        }
        PartStore(folder, whenAsked = false).use { parts ->
            parts.pages.put(ADDRESS, "Глава 7")
            parts.pages.put("https://test.example/unread", "unread")
            parts.pages.put("https://test.example/unknown", "unknown")
            val migration = V94__captured_page_keys_filled(site, lazy { parts.pages }, HeldBackground())
            Database("test/source", file, "source", code = listOf(migration)).use { db ->
                assertEquals(259, (db.dsl.fetchValue("SELECT COUNT(*) FROM captured_page") as Number).toInt())
                val row = db.dsl.fetch("SELECT url, content_keys FROM captured_page WHERE read_at IS NOT NULL").single()
                // V95 retries the 256 missing bodies and the previously unrecognised page without losing their dates.
                val recover =
                    "SELECT COUNT(*) FROM captured_page WHERE read_at IS NULL AND CARDINALITY(content_keys) = 0"
                assertEquals(257, (db.dsl.fetchValue(recover) as Number).toInt())
                val failed = "SELECT url FROM captured_page WHERE read_at IS NULL AND content_keys IS NULL"
                assertEquals("https://test.example/unread", db.dsl.fetchValue(failed))
                assertEquals(ADDRESS, row[0])
                assertEquals(
                    listOf("role:beta", "chapter:Глава 7", "date:2026-12-20T08:00:00Z"),
                    (row[1] as Array<*>).toList(),
                )
                assertEquals("Глава 7", parts.pages.of(ADDRESS))
            }
        }
    }

    @Test
    fun `migration uses the parser of each download even after a later reading`(@TempDir folder: Path) {
        val alpha = AlphaTitles()
        val old = alpha.itemUrl("a10")
        val fresh = alpha.itemUrl("a11")
        val expected = mapOf(old to "Calm bay", fresh to "CALM BAY")
        val file = folder.resolve("source")
        previous(file) { s ->
            val read = "TIMESTAMP WITH TIME ZONE '2026-12-21 12:00:00Z'"
            s.executeUpdate(
                "INSERT INTO captured_page (url, captured_at, read_at) VALUES " +
                    "('$old', TIMESTAMP WITH TIME ZONE '2026-12-20 08:59:59.999999+01', $read), " +
                    "('$fresh', TIMESTAMP WITH TIME ZONE '2026-12-20 09:00:00+01', $read)"
            )
        }
        val previous = Alpha.capitalsFrom
        Alpha.capitalsFrom = Instant.parse("2026-12-20T08:00:00Z")
        try {
            PartStore(folder.resolve("parts"), whenAsked = false).use { parts ->
                for (url in expected.keys) parts.pages.put(url, "title: Calm bay\ntags: harbour")
                val migration = V94__captured_page_keys_filled(alpha, lazy { parts.pages }, HeldBackground())
                Database("test/source", file, "source", code = listOf(migration)).use { db ->
                    val rows = db.dsl.fetch("SELECT url, content_keys[1] FROM captured_page")
                    assertEquals(expected, rows.associate { it[0] as String to it[1] as String })
                    alpha.titlesRead = false
                    val pages = CapturedPageRepository(db.dsl, parts.pages, alpha)
                    val app = AppDatabase(DataFolder(folder.toString()))
                    app.database.use {
                        val tasks = Tasks(HeldBackground(), QueuedTasks(app, listOf(alpha)))
                        val task = Task(WholeKind.CLEAN_CAPTURED_PAGES, source = alpha.id)
                        assertEquals(0, tasks.run(task) { pages.cleanup(it) })
                        assertFalse(alpha.titlesRead)
                    }
                }
            }
        } finally {
            Alpha.capitalsFrom = previous
        }
    }

    /** Use the parser from site-pages.feature. The two titles share a group but their exact keys differ. */
    private class AlphaTitles : Source by Alpha() {
        @Volatile var titlesRead = false

        override fun pageKeyGroup(key: String) = key.lowercase()

        override fun pageKeys(page: CapturedPage): List<String> {
            titlesRead = true
            val titles = mutableListOf<String>()
            PageContents.read { context ->
                val recording =
                    object : ItemStore by context.items {
                        override fun upsert(item: ItemHead, now: Instant) =
                            context.items.upsert(item, now).also { titles.add(item.title) }
                    }
                capture(
                    page,
                    object : SourceContext by context {
                        override val items = recording
                    },
                )
            }
            return titles
        }
    }

    private companion object {
        const val ADDRESS = "https://test.example/work/7?role=beta"
        val site =
            object : Source by TestSource() {
                override fun pageKeys(page: CapturedPage): List<String> =
                    if (page.html == "unknown") emptyList()
                    else
                        listOf(
                            "role:${page.url.substringAfter('=')}",
                            "chapter:${page.html}",
                            "date:${page.capturedAt}",
                        )
            }
    }
}
