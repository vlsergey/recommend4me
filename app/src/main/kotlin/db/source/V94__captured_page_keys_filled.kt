package db.source

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.capture.CapturedHtml
import io.github.vlsergey.recommend4me.capture.PageKeys
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.Source
import java.sql.Connection
import java.sql.SQLException
import java.time.Instant
import java.time.OffsetDateTime
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V94__captured_page_keys_filled::class.java)

/**
 * Ask the site what each successfully read page contains, with its original address and capture time. Only the keys are
 * written. The parser's normal writes, the dates and the HTML are left alone. Missing HTML and pages without reliable
 * keys stay outside cleanup. On a restart the portions already committed are skipped.
 */
@Suppress("ClassName")
class V94__captured_page_keys_filled(
    private val source: Source,
    private val stored: Lazy<CapturedHtml>,
    private val background: Background,
) : BaseJavaMigration() {
    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val total =
            c.createStatement().use { s ->
                s.executeQuery("SELECT COUNT(*) FROM captured_page WHERE $WAITING").use { r ->
                    r.next()
                    r.getLong(1)
                }
            }
        if (total == 0L) return
        val progress = LoggedProgress(log, "${source.id}: saved pages checked for content keys", total)
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            var after: String? = null
            var keyed = 0L
            while (true) {
                val pages = next(c, after)
                if (pages.isEmpty()) break
                keyed += fill(c, pages)
                c.commit()
                progress.advance(pages.size.toLong())
                after = pages.last().url
            }
            progress.ended()
            log.info("{}: {} pages given keys, {} kept without keys", source.id, keyed, total - keyed)
        } catch (failure: SQLException) {
            c.rollback()
            throw failure
        } finally {
            c.autoCommit = autoCommit
        }
    }

    private class Page(val url: String, val capturedAt: Instant)

    /** Advance past pages without keys too, even when a whole portion could not be read. */
    private fun next(c: Connection, after: String?): List<Page> {
        val range = if (after == null) "" else "AND url > ?"
        val sql = "SELECT url, captured_at FROM captured_page WHERE $WAITING $range ORDER BY url LIMIT $PORTION"
        return c.prepareStatement(sql).use { s ->
            if (after != null) s.setString(1, after)
            s.executeQuery().use { r ->
                buildList {
                    while (r.next()) add(Page(r.getString(1), r.getObject(2, OffsetDateTime::class.java).toInstant()))
                }
            }
        }
    }

    /** The workers only read RocksDB and the page. Flyway's connection stays on the migration thread. */
    private fun fill(c: Connection, pages: List<Page>): Int {
        val keys =
            background.sideBySide(
                "captured-page-keys",
                minOf(THREADS, Runtime.getRuntime().availableProcessors()),
                pages.map { page ->
                    {
                        stored.value.of(page.url)?.let { html ->
                            PageKeys.of(source, CapturedPage(page.url, html, page.capturedAt))
                        }
                    }
                },
            )
        return c.prepareStatement("UPDATE captured_page SET content_keys = ? WHERE url = ? AND $WAITING").use { s ->
            keys.forEachIndexed { index, values ->
                if (values != null) {
                    s.setObject(1, values)
                    s.setString(2, pages[index].url)
                    s.addBatch()
                }
            }
            s.executeBatch().size
        }
    }

    private companion object {
        const val WAITING = "read_at IS NOT NULL AND content_keys IS NULL"
        const val PORTION = 256
        const val THREADS = 6
    }
}
