package io.github.vlsergey.recommend4me.source.fanficsme

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.Job
import io.github.vlsergey.recommend4me.source.ScrapeProgress
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.fanficsme.FanficsMe.Companion.BASE
import io.github.vlsergey.recommend4me.source.fanficsme.FanficsMe.Companion.FANDOM
import java.time.Instant
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(FanficsMeSync::class.java)

/**
 * The jobs of fanfics.me, by the site's search of every work ([LIST]: every direction, the latest updated first) —
 * twenty cards a page, each with all the work's header says but its text.
 *
 * UPDATES — from the first page down until the works updated before the last time, then what the site's genres and
 * warnings mean and what the fandoms not described yet are of. SCRAPE_ALL — every page of the search from where the
 * last run stopped, the updates that came out meanwhile, then what the genres, the warnings, the fandoms and the events
 * of every fandom of the works mean. A work's own page — its text, its comments — is read only when the user presses
 * for it ([FanficsMe.refresh]).
 */
class FanficsMeSync(private val context: SourceContext, private val client: FanficsMeClient) {
    private val pages = FanficsMePages(context)

    fun run(mode: SourceMode, job: Job) {
        when (mode) {
            SourceMode.UPDATES -> updates(job)
            SourceMode.SCRAPE_ALL -> whole(job)
            // Not jobs: the pages the browser sends, a page asked for alone
            SourceMode.BROWSER,
            SourceMode.PAGE -> Unit
        }
    }

    private fun updates(job: Job) {
        readFromTop(job, UPDATE_PAGES, context.items.latestUpdate())
        help(job)
        describeFandoms(job)
    }

    private fun whole(job: Job) {
        val knownUntil = context.items.latestUpdate()
        if (job.state(CATALOGUE_DONE) != "true") readCatalogue(job)
        // Updates that came out while the catalogue was read moved to its first pages
        readFromTop(job, UPDATE_PAGES, knownUntil)
        help(job)
        describeFandoms(job)
        readKeywords(job)
        // The next whole scrape reads the catalogue from the start again
        job.setState(NEXT_PAGE, null)
        job.setState(CATALOGUE_DONE, null)
        job.setState(NEXT_FANDOM, null)
        job.setState(COMPLETE, "true")
    }

    private fun readCatalogue(job: Job) {
        var page = job.state(NEXT_PAGE)?.toIntOrNull() ?: 1
        if (page == 1) job.setState(COMPLETE, null)
        var total = job.state(TOTAL_PAGES)?.toIntOrNull() ?: page
        job.phase("catalogue", total = total, processed = page - 1)
        while (page <= total) {
            job.checkCancelled()
            val read = readList(page)
            job.found(read.fresh)
            total = read.totalPages ?: total
            job.setState(TOTAL_PAGES, total.toString())
            job.setState(NEXT_PAGE, (page + 1).toString())
            job.progress(page, total)
            if (page % CHECKPOINT == 0) job.checkpoint()
            if (read.ids.isEmpty()) break
            page++
        }
        job.setState(CATALOGUE_DONE, "true")
        log.info("the whole catalogue is read: {} pages, {} works", total, context.items.count())
    }

    /**
     * From the first page down until a work updated before [knownUntil] — the list is ordered by the time of the
     * update.
     */
    private fun readFromTop(job: Job, maxPages: Int, knownUntil: Instant?) {
        job.phase("feed", total = maxPages)
        for (page in 1..maxPages) {
            job.checkCancelled()
            val read = readList(page)
            job.found(read.fresh)
            job.progress(page)
            val reachedKnown =
                knownUntil != null &&
                    read.ids.any { id -> context.items.find(id)?.updatedAt?.isBefore(knownUntil) == true }
            if (reachedKnown || read.ids.isEmpty() || page >= (read.totalPages ?: page)) break
        }
        job.checkpoint()
    }

    private class Listing(val ids: List<Long>, val fresh: Int, val totalPages: Int?)

    private fun readList(page: Int): Listing {
        val url = "$LIST&page=$page"
        val html = client.get(url) ?: return Listing(emptyList(), 0, null)
        val cards = CARD_ID.findAll(html).map { it.groupValues[1] }.distinct().toList()
        val known = context.items.idsOf(cards)
        val fresh = cards.count { it !in known }
        val ids = pages.read(CapturedPage(url, html, Instant.now()))
        val total = PAGE_LINK.findAll(html).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull()
        return Listing(ids, fresh, total?.coerceAtLeast(page))
    }

    /** The site's help on its genres and its warnings: what each means. */
    private fun help(job: Job) {
        job.phase("dictionary", total = HELP.size)
        HELP.forEachIndexed { i, url ->
            job.checkCancelled()
            client.get(url)?.let { pages.read(CapturedPage(url, it, Instant.now())) }
            job.progress(i + 1)
        }
    }

    /**
     * What the fandoms of the works are of, of those not read of yet: by the rating of the fandoms, which lists every
     * fandom of the site, as long as its pages left are fewer than the fandoms left ([readRating]); the rest each by
     * its own page. A fandom whose page says nothing — or that the site has no more — is told so, blank, and not asked
     * again.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun describeFandoms(job: Job) {
        val fandoms = fandomsByWorks().toSet()
        val unread = { fandoms - context.items.facetDescriptions(FANDOM, fandoms).keys }
        if (unread().isNotEmpty()) readRating(job) { unread().size }
        val left = unread().sorted()
        job.phase("dictionary", total = left.size)
        left.forEachIndexed { i, key ->
            job.checkCancelled()
            val url = "$BASE/fandom$key"
            try {
                client.get(url)?.let { pages.read(CapturedPage(url, it, Instant.now())) }
                if (context.items.facetDescriptions(FANDOM, listOf(key)).isEmpty())
                    context.items.describeFacetValues(FANDOM, mapOf(key to ""))
            } catch (e: Exception) {
                // A BOUNDARY of the crawl: whatever one fandom's page throws is told as the job's error, the fandom
                // asked again by the next run, and the next fandom read
                job.error("fandom $key was not read: ${e.message}")
            }
            job.progress(i + 1, left.size)
        }
    }

    /**
     * Every fandom the works are of, the fandoms of the most works first, then by the key: a page of them at a time,
     * chosen and counted in the database — not every work's fandoms read.
     */
    private fun fandomsByWorks(): List<String> {
        val out = ArrayList<String>()
        do {
            val page = context.items.valuesByUses(FANDOM, out.size, FANDOMS_AT_ONCE).map { it.first }
            out += page
        } while (page.size == FANDOMS_AT_ONCE)
        return out
    }

    /**
     * The pages of the rating of the fandoms, as many as its paginator tells, while they are fewer than the fandoms
     * [left] to read: its first page tells how many there are, and a page fewer of the rating is a request fewer than
     * one of every fandom's own.
     */
    private fun readRating(job: Job, left: () -> Int) {
        var page = 1
        var total = 1
        job.phase("dictionary", total = total)
        while (page <= total && (page == 1 || total - page + 1 < left())) {
            job.checkCancelled()
            val url = "$BASE/fandoms_rating?page=$page"
            val html = client.get(url) ?: break
            pages.read(CapturedPage(url, html, Instant.now()))
            total = RATING_PAGE.findAll(html).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull() ?: total
            job.progress(page, total)
            page++
        }
    }

    /**
     * The events of every fandom the works are of, in its encyclopedia, the fandoms of the most works first: what each
     * event means. Resumed where the last run stopped.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun readKeywords(job: Job) {
        val fandoms = fandomsByWorks()
        var next = job.state(NEXT_FANDOM)?.toIntOrNull() ?: 0
        job.setState(TOTAL_FANDOMS, fandoms.size.toString())
        job.phase("dictionary", total = fandoms.size, processed = next)
        while (next < fandoms.size) {
            job.checkCancelled()
            val url = "$BASE/fandom${fandoms[next]}/keywords"
            try {
                client.get(url)?.let { pages.read(CapturedPage(url, it, Instant.now())) }
            } catch (e: Exception) {
                // A BOUNDARY of the crawl: whatever one fandom's page throws is told as the job's error, and the
                // next fandom read
                job.error("the events of fandom ${fandoms[next]} were not read: ${e.message}")
            }
            next++
            job.setState(NEXT_FANDOM, next.toString())
            job.progress(next, fandoms.size)
        }
    }

    companion object {
        /** The search of every work of every direction, the latest updated first. */
        private const val LIST = "$BASE/find?reit1=0"

        /** The site's help on its genres and on its warnings. */
        private val HELP = listOf("$BASE/html?article=about_genres", "$BASE/html?article=about_warnings")

        /** A card of a work in a list, by its id. */
        private val CARD_ID = Regex("<div id=\"fic_(\\d+)\" class=\"FicTable")

        /** A page of the list in its paginator. */
        private val PAGE_LINK = Regex("[?&]page=(\\d+)#fics")

        /** A page of the rating of the fandoms in its paginator. */
        private val RATING_PAGE = Regex("fandoms_rating\\?page=(\\d+)")

        /** The fandoms read of the database at a time. */
        private const val FANDOMS_AT_ONCE = 10_000

        /** Pages read from the top: of the updates, and after the whole catalogue for those that came out meanwhile. */
        private const val UPDATE_PAGES = 100

        /** Pages of the catalogue between the encodings and retrainings of the whole scrape. */
        private const val CHECKPOINT = 300

        private const val NEXT_PAGE = "nextPage"
        private const val TOTAL_PAGES = "totalPages"
        private const val CATALOGUE_DONE = "catalogueDone"
        private const val NEXT_FANDOM = "nextFandom"
        private const val TOTAL_FANDOMS = "totalFandoms"
        private const val COMPLETE = "complete"

        /**
         * How far the whole catalogue is: the search page by page, then the events of the fandoms; complete once a
         * whole scrape came to its end.
         */
        fun progress(context: SourceContext): ScrapeProgress {
            val next = context.jobState(NEXT_PAGE)?.toIntOrNull()
            return when {
                context.jobState(CATALOGUE_DONE) == "true" -> {
                    val total = context.jobState(TOTAL_FANDOMS)?.toIntOrNull() ?: 0
                    ScrapeProgress(
                        "dictionary",
                        context.jobState(NEXT_FANDOM)?.toIntOrNull() ?: 0,
                        total,
                        complete = false,
                    )
                }
                next != null -> {
                    val total = context.jobState(TOTAL_PAGES)?.toIntOrNull() ?: next
                    ScrapeProgress("catalogue", next - 1, total, complete = false)
                }
                context.jobState(COMPLETE) == "true" -> ScrapeProgress("catalogue", 0, 0, complete = true)
                else -> ScrapeProgress("none", 0, 0, complete = false)
            }
        }
    }
}
