package io.github.vlsergey.recommend4me.source

/** A completed reading. A dictionary can give keys without items, an older plugin items without keys. */
data class ParsedPage(val items: List<Long>, val keys: List<String> = emptyList()) {
    var empty: Boolean = items.isEmpty() && keys.isEmpty()
        internal set
}

/** A site opting into keys from its parser's normal writes. Sites can also include facts specific to their URLs. */
interface PageSource : Source {
    override fun captureWithKeys(page: CapturedPage, context: SourceContext): ParsedPage =
        PageContents.capture(context) { capture(page, it) }

    override fun pageKeys(page: CapturedPage): List<String> = PageContents.read { capture(page, it) }

    override fun pageKeyGroup(key: String): String = PageContents.group(key)
}

/**
 * THE PAGES OF THE SITE THE BROWSER SENDS a [Source]: which it wants, and how it reads them. A part of every source,
 * implemented with it: every site is read of the pages the user opens ([SourceMode.BROWSER]), whatever else it is read
 * by.
 */
interface BrowserTracking {
    /** The addresses of the pages the source wants from the browser, matched against the whole URL. */
    val capturePatterns: List<Regex>

    /**
     * The blocks of a wanted page — CSS selectors — the site fills only after the page has loaded (author.today's
     * comments): the browser sends the page again once one of them is filled, however little the page grew by it.
     */
    val lateBlocks: List<String>
        get() = emptyList()

    /**
     * Reads a page the browser sent — or one kept before ([SourceContext.keepPage]), read again — and writes what it
     * says. Returns the items it touched, by their numbers ([ItemStore.upsert]). A page kept is read again when it is
     * unread: the source failed on it, or it was marked so, as the source came to read its pages otherwise (owner,
     * 2026-12-09: no versions of the way of reading; the dates decide, a page's date of reading taken back by a query).
     * A site that changed the form of its pages is read by the way of the day a page was downloaded
     * ([CapturedPage.capturedAt]), the source's own choice.
     */
    fun capture(page: CapturedPage, context: SourceContext): List<Long>

    /** Return no items and no keys only for a successful empty reading. Throw [PageNotReady] to retry. */
    fun captureWithKeys(page: CapturedPage, context: SourceContext): ParsedPage = ParsedPage(capture(page, context))

    /**
     * The facts this page can supply again, identified within this site. Include the role of its address, every
     * relationship and each chapter's text separately. A newer value can replace an older value of the same key. Runs
     * without a database on saved HTML, using the layout of the day it was captured. Return no keys unless the page can
     * be described completely. Such a page stays and cannot replace another page.
     */
    fun pageKeys(page: CapturedPage): List<String> = emptyList()

    /** Group related keys for a smaller first pass in memory. Only a match of every exact key permits removal. */
    fun pageKeyGroup(key: String): String = key

    /**
     * The requests of the site that bring what it says [tags] — keys of its [facet] — mean, made for the application by
     * the browser from a page of the site the user has open (a site that checks its visitors lets the user's browser
     * in, not the application), and sent back as captured pages under their [WantedPage.url], read by [capture]. Empty:
     * the site does not describe them, or the source reads it otherwise.
     */
    fun describing(facet: String, tags: List<String>): List<WantedPage> = emptyList()
}
