package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.scenario.site.TestSource
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** Test the two stores together. A group narrows down the candidates but only exact facts count. */
class PageCleanupTest {
    private var duringRead: (() -> Unit)? = null
    private val site =
        object : Source by TestSource() {
            override fun pageKeys(page: CapturedPage): List<String> = page.html.lines()

            override fun pageKeyGroup(key: String): String {
                duringRead?.invoke()
                return key.substringBefore(':')
            }
        }

    @Test
    fun `a plugin without its own keys opts out of cleanup`() {
        val old = TestSource()
        val page = CapturedPage("https://test.example/book", "title", Instant.EPOCH)
        assertNull(PageKeys.of(old, page))
        assertEquals("title", old.pageKeyGroup("title"))
    }

    @Test
    fun `only strictly later pages together covering every fact replace a saved page`(@TempDir folder: Path) {
        val app = AppDatabase(DataFolder(folder.toString()))
        app.database.use {
            val tasks = Tasks(HeldBackground(), QueuedTasks(app, listOf(site)))
            PartStore(folder.resolve("parts"), whenAsked = false).use { parts ->
                Database("test/source", folder.resolve("source"), "source").use { db ->
                    val pages = CapturedPageRepository(db.dsl, parts.pages, site)
                    checkCoverage(pages, parts.pages, tasks)
                    checkEmpty(pages, parts.pages)
                }
            }
        }
    }

    private fun checkEmpty(pages: CapturedPageRepository, html: CapturedHtml) {
        val at = Instant.parse("2026-12-10T10:00:00Z")
        pages.keep("blank", "loading", null, at, null, emptyArray())
        val first = pages.read("blank")!!.first
        assertTrue(first.rereading)
        pages.keep("blank", "with text", null, at.plusSeconds(1), null, null)
        assertFalse(pages.discardEmpty(first))
        assertEquals("with text", html.of("blank"))
        val second = pages.read("blank")!!.first
        assertFalse(second.rereading)
        assertTrue(pages.markRead(second, at.plusSeconds(2), 1, arrayOf("chapter:1:2")))
        assertFalse(pages.discardEmpty(second))
        pages.keep("another", "empty", null, at, null, null)
        assertTrue(pages.discardEmpty(pages.read("another")!!.first))
        assertNull(html.of("another"))
        assertFalse("another" in pages.unread())
    }

    private fun checkCoverage(pages: CapturedPageRepository, html: CapturedHtml, tasks: Tasks) {
        val first = Instant.parse("2026-12-10T10:00:00Z")
        val second = first.plusSeconds(1)
        val anchor = first.plusSeconds(2)
        val last = first.plusSeconds(3)
        val task = Task(WholeKind.CLEAN_CAPTURED_PAGES, source = site.id)
        fun clean(since: Instant? = null) =
            tasks.run(task) { if (since == null) pages.cleanup(it) else pages.cleanup(it, since) }
        fun save(url: String, at: Instant, vararg facts: String) {
            val page = CapturedPage(url, facts.joinToString("\n"), at)
            pages.keep(url, page.html, null, at, at, PageKeys.of(site, page))
        }

        assertFalse(pages.cleanupDue(null))
        save("list", first, "A:beta", "B:beta")
        save("first-work", second, "A:beta")
        save("different-role", second, "B:coauthor")
        save("tie-1", first, "C:title")
        save("tie-2", first, "C:title")
        save("missing", second, "B:beta")
        html.forget(listOf("missing"))
        pages.keep("unread", "B:beta", null, second, null, arrayOf("B"))
        pages.keep("unknown", "A:beta", null, first, first, null)
        pages.keep("empty", "A:beta", null, first, first, emptyArray())
        assertTrue(pages.cleanupDue(null))
        assertFalse(pages.cleanupDue(anchor))
        assertEquals(0, clean())
        val before = pages.recent(20).map { it.url }.toSet()
        assertEquals(9, before.size)

        // Read the second work after the anchor. The first replacement predates it.
        assertTrue(pages.markRead(pages.read("unread")!!.first, last, null, arrayOf("B:beta")))
        assertTrue(pages.cleanupDue(anchor))
        duringRead = {
            duringRead = null
            save("unread", last, "B:beta")
        }
        assertNull(clean(anchor))
        assertEquals(before, pages.recent(20).map { it.url }.toSet())
        assertEquals("A:beta\nB:beta", html.of("list"))
        assertEquals(1, clean(anchor))
        assertEquals(before - "list", pages.recent(20).map { it.url }.toSet())
        assertNull(html.of("list"))
        assertEquals("B:beta", html.of("unread"))
        assertEquals(0, clean())
    }
}
