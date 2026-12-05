package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.database.source.tables.references.CAPTURED_PAGE
import io.github.vlsergey.recommend4me.source.PageParser
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A kept page: its address, the item it is of, when it came and which parser read it. */
data class KeptPage(val url: String, val itemId: Long?, val capturedAt: Instant, private val parserVersion: Int) {
    /** Whether its source read it: false of one it failed on ([CapturedPageRepository.UNREAD]). */
    val read: Boolean
        get() = parserVersion != CapturedPageRepository.UNREAD
}

/**
 * The pages one source keeps to read again when its parser changes: what each is, in the database — what they are
 * chosen by —, their HTML outside it ([CapturedHtml]).
 */
class CapturedPageRepository(private val db: DSLContext, private val html: CapturedHtml) {

    /**
     * The page [html] of [url], downloaded [now], kept with the version of the way it was read by: its HTML first, a
     * stop between leaving a page's HTML no row names, written over as it comes again.
     */
    fun keep(url: String, html: String, itemId: Long?, now: Instant, parserVersion: Int) {
        val key = url.take(URL_WIDTH)
        this.html.put(key, html)
        db.insertInto(CAPTURED_PAGE)
            .set(CAPTURED_PAGE.URL, key)
            .set(CAPTURED_PAGE.ITEM_ID, itemId)
            .set(CAPTURED_PAGE.CAPTURED_AT, now)
            .set(CAPTURED_PAGE.PARSER_VERSION, parserVersion)
            .onDuplicateKeyUpdate()
            .set(CAPTURED_PAGE.ITEM_ID, itemId)
            .set(CAPTURED_PAGE.CAPTURED_AT, now)
            .set(CAPTURED_PAGE.PARSER_VERSION, parserVersion)
            .execute()
    }

    /**
     * The addresses of the pages read by another version than the way of reading of their day of the [parsers] has
     * ([PageParser]), oldest first.
     */
    fun misread(parsers: List<PageParser>): List<String> =
        db.select(CAPTURED_PAGE.URL)
            .from(CAPTURED_PAGE)
            .where(misreadOf(parsers))
            .orderBy(CAPTURED_PAGE.CAPTURED_AT)
            .fetch { it.value1()!! }

    /** Whether a page was read by another version than the way of reading of its day ([misread]). */
    fun anyMisread(parsers: List<PageParser>): Boolean = db.fetchExists(CAPTURED_PAGE, misreadOf(parsers))

    /**
     * The pages read by another version than the way of reading of their day: of every way, the pages downloaded from
     * its date till the next one's.
     */
    private fun misreadOf(parsers: List<PageParser>): Condition {
        val sorted = parsers.sortedBy { it.since ?: Instant.MIN }
        return DSL.or(
            sorted.mapIndexed { i, p ->
                val until = sorted.getOrNull(i + 1)?.since
                (p.since?.let { CAPTURED_PAGE.CAPTURED_AT.ge(it) } ?: DSL.noCondition())
                    .and(until?.let { CAPTURED_PAGE.CAPTURED_AT.lt(it) } ?: DSL.noCondition())
                    .and(CAPTURED_PAGE.PARSER_VERSION.ne(p.version))
            }
        )
    }

    /** The page with its HTML. */
    fun read(url: String): Pair<KeptPage, String>? =
        db.selectFrom(CAPTURED_PAGE).where(CAPTURED_PAGE.URL.eq(url)).fetchOne()?.let { row ->
            html.of(url)?.let { KeptPage(row.url!!, row.itemId, row.capturedAt!!, row.parserVersion!!) to it }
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

    fun markRead(url: String, version: Int, itemId: Long?) {
        db.update(CAPTURED_PAGE)
            .set(CAPTURED_PAGE.PARSER_VERSION, version)
            // The item it gave, read; of one it failed on, the one it gave before
            .set(CAPTURED_PAGE.ITEM_ID, DSL.coalesce(DSL.`val`(itemId), CAPTURED_PAGE.ITEM_ID))
            .where(CAPTURED_PAGE.URL.eq(url))
            .execute()
    }

    /** The pages kept last, newest first. */
    fun recent(limit: Int): List<KeptPage> =
        db.select(CAPTURED_PAGE.URL, CAPTURED_PAGE.ITEM_ID, CAPTURED_PAGE.CAPTURED_AT, CAPTURED_PAGE.PARSER_VERSION)
            .from(CAPTURED_PAGE)
            .orderBy(CAPTURED_PAGE.CAPTURED_AT.desc())
            .limit(limit)
            .fetch { KeptPage(it.value1()!!, it.value2(), it.value3()!!, it.value4()!!) }

    companion object {
        /**
         * The version a page the source failed to read is kept with (#28): no way of reading has it ([PageParser]), so
         * the page is read again at the next start, and again till it is read.
         */
        const val UNREAD = 0

        /** The longest address of a page kept: the width of its column. */
        private const val URL_WIDTH = 2000
    }
}
