package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.CAPTURED_PAGE
import io.github.vlsergey.recommend4me.source.Source
import java.time.Instant
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A kept page: its address, the item it is of, when it came and when it was read — none: not read ([read]). */
data class KeptPage(
    val url: String,
    val itemId: Long?,
    val capturedAt: Instant,
    private val readAt: Instant?,
    val rereading: Boolean = false,
) {
    /** Whether its source read it: false of one it failed on or one marked to be read again. */
    val read: Boolean
        get() = readAt != null
}

/**
 * The pages one source keeps to read again: what each is, in the database — what they are chosen by —, their HTML
 * outside it ([CapturedHtml]). A page is read again when it is unread — its source failed on it, or it was marked so as
 * the source came to read its pages otherwise, its date of reading taken back by a query (owner, 2026-12-09: no
 * versions of the way of reading, "whether anything is to be updated is to be tracked by dates").
 */
class CapturedPageRepository(private val db: DSLContext, private val html: CapturedHtml, private val source: Source) {
    private val editing = ReentrantLock()
    private var revision = 0L

    /**
     * The page [html] of [url], downloaded [now], kept read [readAt] — none: its source failed on it —: its HTML first,
     * a stop between leaving a page's HTML no row names, written over as it comes again.
     */
    fun keep(url: String, html: String, itemId: Long?, now: Instant, readAt: Instant?, keys: Array<String?>?) =
        editing.withLock {
            revision++
            val key = url.take(URL_WIDTH)
            val contents = keys?.takeIf { key == url && (readAt != null || it.isEmpty()) }
            this.html.put(key, html)
            db.insertInto(CAPTURED_PAGE)
                .set(CAPTURED_PAGE.URL, key)
                .set(CAPTURED_PAGE.ITEM_ID, itemId)
                .set(CAPTURED_PAGE.CAPTURED_AT, now)
                .set(CAPTURED_PAGE.READ_AT, readAt)
                .set(CAPTURED_PAGE.CONTENT_KEYS, contents)
                .onDuplicateKeyUpdate()
                .set(CAPTURED_PAGE.ITEM_ID, itemId)
                .set(CAPTURED_PAGE.CAPTURED_AT, now)
                .set(CAPTURED_PAGE.READ_AT, readAt)
                .set(CAPTURED_PAGE.CONTENT_KEYS, contents)
                .execute()
            Unit
        }

    /** The addresses of the pages unread, oldest first. */
    fun unread(): List<String> =
        db.select(CAPTURED_PAGE.URL)
            .from(CAPTURED_PAGE)
            .where(CAPTURED_PAGE.READ_AT.isNull)
            .orderBy(CAPTURED_PAGE.CAPTURED_AT)
            .fetch { it.value1()!! }

    /** Whether a page is unread ([unread]). */
    fun anyUnread(): Boolean = db.fetchExists(CAPTURED_PAGE, CAPTURED_PAGE.READ_AT.isNull)

    /** The page with its HTML. */
    fun read(url: String): Pair<KeptPage, String>? = editing.withLock {
        db.selectFrom(CAPTURED_PAGE).where(CAPTURED_PAGE.URL.eq(url)).fetchOne()?.let { row ->
            val recover = row.readAt == null && row.contentKeys?.isEmpty() == true
            html.of(url)?.let { KeptPage(row.url!!, row.itemId, row.capturedAt!!, row.readAt, recover) to it }
        }
    }

    /** The pages kept of the item [itemId] gone, as the work is removed: their HTML, then their rows. */
    fun forget(itemId: Long) = editing.withLock {
        revision++
        html.forget(
            db.select(CAPTURED_PAGE.URL).from(CAPTURED_PAGE).where(CAPTURED_PAGE.ITEM_ID.eq(itemId)).fetch {
                it.value1()!!
            }
        )
        db.deleteFrom(CAPTURED_PAGE).where(CAPTURED_PAGE.ITEM_ID.eq(itemId)).execute()
        Unit
    }

    private fun pending(page: KeptPage) =
        CAPTURED_PAGE.URL.eq(page.url)
            .and(CAPTURED_PAGE.CAPTURED_AT.eq(page.capturedAt))
            .and(CAPTURED_PAGE.READ_AT.isNull)

    /** Only discard the snapshot actually parsed. A fresh capture may have replaced it during parsing. */
    fun discardEmpty(page: KeptPage): Boolean = editing.withLock {
        if (db.deleteFrom(CAPTURED_PAGE).where(pending(page)).execute() == 0) return false
        revision++
        html.forget(listOf(page.url))
        true
    }

    /** A capture that replaced this page while its HTML was being parsed must retain its own keys and date. */
    fun markRead(page: KeptPage, at: Instant, itemId: Long?, keys: Array<String?>?): Boolean = editing.withLock {
        revision++
        db.update(CAPTURED_PAGE)
            .set(CAPTURED_PAGE.READ_AT, at)
            .set(CAPTURED_PAGE.CONTENT_KEYS, keys)
            // The item it gave, read; of one it failed on, the one it gave before
            .set(CAPTURED_PAGE.ITEM_ID, DSL.coalesce(DSL.`val`(itemId), CAPTURED_PAGE.ITEM_ID))
            .where(pending(page))
            .execute() != 0
    }

    /** A successful new reading may cover an older page even if the older page came from a different kind of URL. */
    fun cleanupDue(since: Instant?): Boolean = db.fetchExists(CAPTURED_PAGE, readableSince(since))

    /**
     * Do not keep a writer waiting during either the scan or the plugin's reads. Any concurrent edit, including
     * replacement of a page relied on as evidence, invalidates the result and asks for another turn.
     */
    fun cleanup(reads: WholeReads, since: Instant? = null): Int? {
        val before = editing.withLock { revision }
        val covered = PageCoverage(db, html, source).covered(reads, since)
        return editing.withLock {
            if (before != revision) return null
            if (covered.isNotEmpty()) {
                revision++
                covered.chunked(DELETE_BATCH).forEach { urls ->
                    db.deleteFrom(CAPTURED_PAGE).where(CAPTURED_PAGE.URL.oneOf(urls)).execute()
                    html.forget(urls)
                }
            }
            covered.size
        }
    }

    /** The pages kept last, newest first. */
    fun recent(limit: Int): List<KeptPage> =
        db.select(CAPTURED_PAGE.URL, CAPTURED_PAGE.ITEM_ID, CAPTURED_PAGE.CAPTURED_AT, CAPTURED_PAGE.READ_AT)
            .from(CAPTURED_PAGE)
            .orderBy(CAPTURED_PAGE.CAPTURED_AT.desc())
            .limit(limit)
            .fetch { KeptPage(it.value1()!!, it.value2(), it.value3()!!, it.value4()) }

    private companion object {
        /** The longest address of a page kept: the width of its column. */
        const val URL_WIDTH = 2000
        const val DELETE_BATCH = 500
    }
}
