package io.github.vlsergey.recommend4me.source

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

    /**
     * The requests of the site that bring what it says [tags] — keys of its [facet] — mean, made for the application by
     * the browser from a page of the site the user has open (a site that checks its visitors lets the user's browser
     * in, not the application), and sent back as captured pages under their [WantedPage.url], read by [capture]. Empty:
     * the site does not describe them, or the source reads it otherwise.
     */
    fun describing(facet: String, tags: List<String>): List<WantedPage> = emptyList()
}
