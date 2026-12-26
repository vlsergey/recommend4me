package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.PageNotReady
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.Unavailable
import io.github.vlsergey.recommend4me.source.WantedPage
import java.time.Instant
import kotlin.concurrent.withLock
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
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
 * The browser sends pages the user opens. Keep pages that supplied data and pages that failed to parse. A failed page
 * stays unread until a successful attempt at the next store opening.
 */
@Service
class Captures(
    private val stores: Stores,
    private val contexts: SourceContexts,
    private val background: Background,
    private val events: ApplicationEventPublisher,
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
        var unavailable = false
        val own = contexts.of(store.id)
        val context =
            object : SourceContext by own {
                override val items: ItemStore =
                    object : ItemStore by own.items {
                        override fun availability(itemId: Long, reason: Unavailable?, checkedAt: Instant) {
                            if (reason != null) unavailable = true
                            own.items.availability(itemId, reason, checkedAt)
                        }

                        override fun saveParts(itemId: Long, parts: List<PartData>, whole: Boolean) {
                            own.items.saveParts(itemId, parts, whole)
                            parts.forEach { p ->
                                p.content?.let { texts += CapturedPart(ItemKey(store.id, itemId), p.title, it.length) }
                            }
                        }
                    }
            }
        // A page the source failed on kept unread, read again at the next start
        val page = CapturedPage(url, html, now)
        var deferred = false
        val parsed =
            try {
                store.source.captureWithKeys(page, context)
            } catch (e: Exception) {
                deferred = e is PageNotReady
                log.warn("{}: the page {} was not read: {}", store.id, url, e.message)
                null
            }
        val items = parsed?.items.orEmpty()
        val keys = if (unavailable) null else parsed?.let { PageKeys.after(url, it.keys) }
        store.writing.withLock {
            // A notice or an empty response must never replace the last useful copy of this URL.
            if (!unavailable && parsed?.empty != true)
                store.pages.keep(
                    url,
                    html,
                    items.firstOrNull(),
                    now,
                    parsed?.let { Instant.now() },
                    if (deferred) emptyArray() else keys,
                )
            // The answer of a request the source wanted: not asked again, whatever it said
            store.wanted.fetched(url, now)
        }
        if (keys != null) events.publishEvent(SitePageReadEvent(store.id))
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
     * As the site's files are opened ([SiteStoreOpenEvent]), its kept pages unread — those the source failed to read,
     * those marked to be read again as the source came to read its pages otherwise — read again, in the background:
     * thousands of pages kept the start, and the works the last run left with it, waiting (2026-11-18). Reading pages
     * is no computation: out of the queue.
     */
    @Order(1)
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        // What the data say: some kept page unread
        val s = stores.source(event.source) ?: return
        if (s.pages.anyUnread()) background.start("reparse") { reparse(s) }
    }

    /** The kept pages unread read again: those the source fails on again kept unread, read again at the next start. */
    // A source's parser is a plugin reading a site's page: one page it fails on any way leaves the others to be read
    @Suppress("TooGenericExceptionCaught")
    private fun reparse(s: SourceStore) {
        val older = s.pages.unread()
        if (older.isEmpty()) return
        log.info("{}: reading {} kept pages again", s.id, older.size)
        var failed = 0
        var discarded = 0
        older.forEach { url ->
            val (page, html) = s.pages.read(url) ?: return@forEach
            if (page.read) return@forEach
            val parsed =
                try {
                    val original = CapturedPage(page.url, html, page.capturedAt, page.rereading)
                    s.source.captureWithKeys(original, contexts.of(s.id, recovering = page.rereading))
                } catch (e: Exception) {
                    log.warn("{}: the kept page {} cannot be read: {}", s.id, url, e.message)
                    failed++
                    return@forEach
                }
            if (parsed.empty) {
                if (s.pages.discardEmpty(page)) discarded++
                return@forEach
            }
            val keys = PageKeys.after(page.url, parsed.keys)
            if (s.pages.markRead(page, Instant.now(), parsed.items.firstOrNull(), keys) && keys != null)
                events.publishEvent(SitePageReadEvent(s.id))
        }
        log.info("{}: discarded {} empty pages after reading {} again", s.id, discarded, older.size)
        if (failed > 0)
            log.warn("{}: {} of {} kept pages not read, to be read at the next start", s.id, failed, older.size)
    }

    companion object {
        /** The requests a captured page's answer hands the browser at most: made one by one, a few seconds' work. */
        const val WANTED_AT_ONCE = 10
    }
}
