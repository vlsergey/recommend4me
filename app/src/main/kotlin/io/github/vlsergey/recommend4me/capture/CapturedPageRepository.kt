package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.database.source.tables.references.CAPTURED_PAGE
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A kept page: its address, the item it is of, when it came and when it was read — none: not read ([read]). */
data class KeptPage(val url: String, val itemId: Long?, val capturedAt: Instant, private val readAt: Instant?) {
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
class CapturedPageRepository(private val db: DSLContext, private val html: CapturedHtml) {

    /**
     * The page [html] of [url], downloaded [now], kept read [readAt] — none: its source failed on it —: its HTML first,
     * a stop between leaving a page's HTML no row names, written over as it comes again.
     */
    fun keep(url: String, html: String, itemId: Long?, now: Instant, readAt: Instant?) {
        val key = url.take(URL_WIDTH)
        this.html.put(key, html)
        db.insertInto(CAPTURED_PAGE)
            .set(CAPTURED_PAGE.URL, key)
            .set(CAPTURED_PAGE.ITEM_ID, itemId)
            .set(CAPTURED_PAGE.CAPTURED_AT, now)
            .set(CAPTURED_PAGE.READ_AT, readAt)
            .onDuplicateKeyUpdate()
            .set(CAPTURED_PAGE.ITEM_ID, itemId)
            .set(CAPTURED_PAGE.CAPTURED_AT, now)
            .set(CAPTURED_PAGE.READ_AT, readAt)
            .execute()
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
    fun read(url: String): Pair<KeptPage, String>? =
        db.selectFrom(CAPTURED_PAGE).where(CAPTURED_PAGE.URL.eq(url)).fetchOne()?.let { row ->
            html.of(url)?.let { KeptPage(row.url!!, row.itemId, row.capturedAt!!, row.readAt) to it }
        }

    /** The pages kept of the item [itemId] gone, as the work is removed: their HTML, then their rows. */
    fun forget(itemId: Long) {
        html.forget(
            db.select(CAPTURED_PAGE.URL).from(CAPTURED_PAGE).where(CAPTURED_PAGE.ITEM_ID.eq(itemId)).fetch {
                it.value1()!!
            }
        )
        db.deleteFrom(CAPTURED_PAGE).where(CAPTURED_PAGE.ITEM_ID.eq(itemId)).execute()
    }

    /** The page of [url] read again [at] — none: its source failed on it again, read at the next start. */
    fun markRead(url: String, at: Instant?, itemId: Long?) {
        db.update(CAPTURED_PAGE)
            .set(CAPTURED_PAGE.READ_AT, at)
            // The item it gave, read; of one it failed on, the one it gave before
            .set(CAPTURED_PAGE.ITEM_ID, DSL.coalesce(DSL.`val`(itemId), CAPTURED_PAGE.ITEM_ID))
            .where(CAPTURED_PAGE.URL.eq(url))
            .execute()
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
    }
}
