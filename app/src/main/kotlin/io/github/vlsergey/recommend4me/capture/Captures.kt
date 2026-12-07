package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageParser
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.WantedPage
import java.time.Instant
import kotlin.concurrent.withLock
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(Captures::class.java)

/** A part whose text a captured page gave: the item, the part's title, how long its text is. */
class CapturedPart(val item: ItemKey, val title: String?, val length: Int)

/**
 * What a captured page gave: the source that took it, the items it touched, the parts whose text it gave — and the
 * requests of the site the source still wants the browser to make for it ([WantedPage]), made from the page's own tab.
 */
class Captured(
    val source: String?,
    val items: List<ItemKey>,
    val parts: List<CapturedPart> = emptyList(),
    val wanted: List<WantedPage> = emptyList(),
)

/**
 * THE BROWSER TRACKING MODE: the pages the user opens, sent by the extension. Every page a source wants is kept
 * (gzipped, in the source database) and handed to the source; a kept page is handed to it again when the source's way
 * of reading of their day changes ([PageParser][io.github.vlsergey.recommend4me.source.PageParser]).
 */
@Service
class Captures(
    private val stores: Stores,
    private val contexts: SourceContexts,
    private val background: Background,
) {

    private fun tracking(): List<SourceStore> = stores.sources

    /**
     * The addresses every source wants, and the blocks of its pages filled late
     * ([Source.lateBlocks][io.github.vlsergey.recommend4me.source.Source.lateBlocks]), by source.
     */
    fun patterns(): Map<String, Pair<List<String>, List<String>>> =
        tracking().associate { s -> s.id to (s.source.capturePatterns.map { it.pattern } to s.source.lateBlocks) }

    // A source's parser is a plugin reading a site's page: it may fail any way, and the page is kept all the same
    @Suppress("TooGenericExceptionCaught")
    fun capture(url: String, sent: String): Captured {
        val store =
            tracking().firstOrNull { s -> s.source.capturePatterns.any { it.matches(url) } }
                ?: return Captured(null, emptyList())
        // The extension and the userscript strip them themselves; an older version of them does not
        val html = PageSecrets.stripped(sent)
        val now = Instant.now()
        val started = System.currentTimeMillis()
        // The parts whose text the page gave, as the source saves them: the user sees a chapter's text went
        val texts = ArrayList<CapturedPart>()
        val own = contexts.of(store.id)
        val context =
            object : SourceContext by own {
                override val items: ItemStore =
                    object : ItemStore by own.items {
                        override fun saveParts(itemId: Long, parts: List<PartData>, whole: Boolean) {
                            own.items.saveParts(itemId, parts, whole)
                            parts.forEach { p ->
                                p.content?.let { texts += CapturedPart(ItemKey(store.id, itemId), p.title, it.length) }
                            }
                        }
                    }
            }
        // A page the source failed on kept unread, read again at the next start
        var version = PageParser.of(store.source.parsers, now).version
        val items =
            try {
                store.source.capture(CapturedPage(url, html, now), context)
            } catch (e: Exception) {
                log.warn("{}: the page {} was not read: {}", store.id, url, e.message)
                version = CapturedPageRepository.UNREAD
                emptyList()
            }
        store.writing.withLock {
            store.pages.keep(url, html, items.firstOrNull(), now, version)
            // The answer of a request the source wanted: not asked again, whatever it said
            store.wanted.fetched(url, now)
        }
        log.info(
            "{}: {} gave {} items, the text of {} parts, in {} ms",
            store.id,
            url,
            items.size,
            texts.size,
            System.currentTimeMillis() - started,
        )
        return Captured(store.id, items.map { ItemKey(store.id, it) }, texts, store.wanted.awaited(WANTED_AT_ONCE))
    }

    /** The pages kept last of every source, newest first. */
    fun recent(limit: Int): List<Pair<String, KeptPage>> =
        tracking()
            .flatMap { s -> s.pages.recent(limit).map { s.id to it } }
            .sortedByDescending { it.second.capturedAt }
            .take(limit)

    /**
     * On the start, the kept pages read by an older parser, and those the source failed to read, read again — in the
     * background: thousands of pages of a parser grown kept the start, and the works the last run left with it, waiting
     * (2026-11-18). Reading pages is no computation: out of the queue.
     */
    @Order(1)
    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        // What the data say: some kept page read by another version than the way of reading of its day
        if (stores.sources.any { it.pages.anyMisread(it.source.parsers) }) background.start("reparse") { reparse() }
    }

    /**
     * The kept pages read by another version than the way of reading of their day has read again: those it fails on
     * again kept unread ([CapturedPageRepository.UNREAD]), read again at the next start.
     */
    // A source's parser is a plugin reading a site's page: one page it fails on any way leaves the others to be read
    @Suppress("TooGenericExceptionCaught")
    private fun reparse() {
        stores.sources.forEach { s ->
            val parsers = s.source.parsers
            val older = s.pages.misread(parsers)
            if (older.isEmpty()) return@forEach
            log.info("{}: reading {} kept pages again", s.id, older.size)
            val context = contexts.of(s.id)
            var failed = 0
            older.forEach { url ->
                val (page, html) = s.pages.read(url) ?: return@forEach
                val items =
                    try {
                        s.source.capture(CapturedPage(page.url, html, page.capturedAt), context)
                    } catch (e: Exception) {
                        log.warn("{}: the kept page {} cannot be read: {}", s.id, url, e.message)
                        null
                    }
                if (items == null) failed++
                val version =
                    if (items == null) CapturedPageRepository.UNREAD
                    else PageParser.of(parsers, page.capturedAt).version
                s.pages.markRead(url, version, items?.firstOrNull())
            }
            if (failed > 0)
                log.warn("{}: {} of {} kept pages not read, to be read at the next start", s.id, failed, older.size)
        }
    }

    companion object {
        /** The requests a captured page's answer hands the browser at most: made one by one, a few seconds' work. */
        const val WANTED_AT_ONCE = 10
    }
}
