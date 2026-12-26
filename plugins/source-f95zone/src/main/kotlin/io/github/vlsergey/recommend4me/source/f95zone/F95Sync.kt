package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.Job
import io.github.vlsergey.recommend4me.source.ScrapeProgress
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.Unavailable
import java.io.IOException
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import tools.jackson.core.JacksonException

private val log = LoggerFactory.getLogger(F95Sync::class.java)

/**
 * The jobs of f95zone: the feed (cheap, 90 games per request; it also lists the pictures, which the application
 * analyses on its own) and the thread pages (one request per game).
 *
 * UPDATES — what is new since the last time, from the top of the feed until known updates. SCRAPE_ALL — the whole
 * catalogue: every feed page from where the last run stopped, the updates that came out meanwhile, then the thread page
 * of every game, the graded ones first and newest first. Every [CHECKPOINT] thread pages the texts are encoded and the
 * model retrained.
 */
class F95Sync(
    private val context: SourceContext,
    private val client: F95Client,
    private val threads: F95Threads,
    private val prefixes: F95Prefixes,
    private val games: F95Games,
    private val tags: TagNames,
) {
    fun run(mode: SourceMode, job: Job) {
        val loggedIn = loadDictionary(job)
        when (mode) {
            SourceMode.UPDATES -> updates(job, loggedIn)
            SourceMode.SCRAPE_ALL -> initial(job, loggedIn)
            // Not jobs: the pages the browser sends, a page asked for alone
            SourceMode.BROWSER,
            SourceMode.PAGE -> Unit
        }
        job.message(
            when {
                client.cookie == null -> NO_COOKIE
                !loggedIn -> COOKIE_REJECTED
                else -> null
            }
        )
    }

    /**
     * New updates only. THE OLD CATALOGUE IS LEFT TO THE WHOLE SCRAPE: after a feed-only pass there are thousands of
     * games without thread pages, and a quick look for news must not turn into a night of downloading them.
     */
    private fun updates(job: Job, loggedIn: Boolean) {
        val knownUntil = context.items.latestUpdate()
        val pages = (context.settings.get(F95Client.MAX_PAGES)?.toIntOrNull() ?: 5).coerceIn(1, 400)
        readFromTop(job, pages, knownUntil)
        // Pages read without a session lack their spoilers: once a session works they are read again
        fetchDetails(
            job,
            threads.needingDetails(includeGuestPages = loggedIn, since = knownUntil?.minus(RECENT)),
            loggedIn,
        )
        tags.infer()
    }

    private fun initial(job: Job, loggedIn: Boolean) {
        val knownUntil = context.items.latestUpdate()
        if (job.state(FEED_DONE) != "true") readWholeFeed(job)
        // Updates that came out while the feed was read moved to its first pages
        readFromTop(job, CATCH_UP_PAGES, knownUntil)
        val graded = context.gradedItems()
        val pending = threads.needingDetails(includeGuestPages = loggedIn).sortedByDescending { it in graded }
        val gradedPending = pending.count { it in graded }
        // How far the thread pages are, written as they go: what the progress of the catalogue reads ([progress])
        job.setState(DETAILS_TOTAL, pending.size.toString())
        job.setState(DETAILS_DONE, "0")
        fetchDetails(job, pending, loggedIn) { done ->
            // Their texts go to the model as soon as they are in, not at the next round number
            if (done % CHECKPOINT == 0 || done == gradedPending) {
                tags.infer()
                job.checkpoint()
                job.setState(DETAILS_DONE, done.toString())
            }
        }
        tags.infer()
        // The next whole scrape reads the feed from the start again
        job.setState(NEXT_PAGE, null)
        job.setState(FEED_DONE, null)
        job.setState(DETAILS_TOTAL, null)
        job.setState(DETAILS_DONE, null)
        job.setState(COMPLETE, "true")
    }

    private fun readWholeFeed(job: Job) {
        var page = job.state(NEXT_PAGE)?.toIntOrNull() ?: 1
        // A whole scrape begun anew: the catalogue no longer complete till it ends
        if (page == 1) job.setState(COMPLETE, null)
        var total = job.state(TOTAL_PAGES)?.toIntOrNull() ?: page
        job.phase("feed", total = total, processed = page - 1)
        val groups = prefixes.groups()
        while (page <= total) {
            job.checkCancelled()
            val feed = client.fetchFeedPage(page)
            val now = Instant.now()
            job.found(feed.items.count { games.fromFeed(it, now, groups) })
            total = feed.totalPages
            job.setState(TOTAL_PAGES, total.toString())
            job.setState(NEXT_PAGE, (page + 1).toString())
            job.progress(page, total)
            if (feed.items.isEmpty()) break
            page++
        }
        job.setState(FEED_DONE, "true")
        log.info("the whole feed is read: {} pages, {} games", total, context.items.count())
    }

    /** From the first page down until updates older than [knownUntil] — the feed is ordered by update time. */
    private fun readFromTop(job: Job, maxPages: Int, knownUntil: Instant?) {
        job.phase("feed", total = maxPages)
        val groups = prefixes.groups()
        for (page in 1..maxPages) {
            job.checkCancelled()
            val feed = client.fetchFeedPage(page)
            val now = Instant.now()
            job.found(feed.items.count { games.fromFeed(it, now, groups) })
            job.progress(page)
            val reachedKnown = knownUntil != null && feed.items.any { it.updatedAt < knownUntil }
            if (reachedKnown || page >= feed.totalPages || feed.items.isEmpty()) break
        }
    }

    private fun fetchDetails(job: Job, pending: List<Long>, loggedIn: Boolean, afterEach: (done: Int) -> Unit = {}) {
        job.phase("details", total = pending.size)
        pending.forEachIndexed { i, id ->
            job.checkCancelled()
            fetchDetails(job, id, loggedIn)
            job.progress(i + 1)
            afterEach(i + 1)
        }
    }

    /**
     * Reads the thread page of one game of the job. A boundary: one game that fails — the site, its page, the database
     * — must not stop the job, so whatever it throws is told to the job as an error of that game.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun fetchDetails(job: Job, id: Long, loggedIn: Boolean) {
        try {
            val sawSession = fetchThread(id)
            if (loggedIn && sawSession == false) job.session(false)
        } catch (e: Exception) {
            job.error("game $id was not loaded: ${e.message}")
        }
    }

    /**
     * Reads the thread page of a game for its current version; whether the site saw a session, or null for an unknown
     * game.
     */
    fun fetchThread(id: Long): Boolean? {
        val item = context.items.find(id) ?: return null
        val thread = item.siteId.toLong()
        val requested = Instant.now()
        val fetched =
            try {
                client.fetchThread(thread)
            } catch (e: F95Exception) {
                // A 403 can be a browser challenge. Keep the temporary, version-specific refusal separate.
                when (e.status) {
                    FORBIDDEN -> threads.markRefused(id, item.version, FORBIDDEN)
                    NOT_FOUND -> context.items.availability(id, Unavailable.NOT_FOUND, requested)
                    GONE -> context.items.availability(id, Unavailable.GONE, requested)
                }
                throw e
            }
        val capturedAt = Instant.now()
        val page = ThreadPageParser.parse(fetched.html)
        // Not the game's page — an error or a login page answered with 200: nothing written, the kept copy kept, asked
        // again later
        if (!page.hasFirstPost) throw F95Exception("thread $thread came without its first post")
        games.fromThread(id, page, fetched.loggedIn, requested, fresh = true)
        // The saved body carries the header and first post, but neither the session nor proof of a fresh visit.
        val compact = CapturedPage(F95Client.threadUrl(thread), page.compactHtml, capturedAt)
        val keys = F95PageKeys.thread(thread.toString(), page, fresh = false, loggedIn = false)
        context.keepPage(compact, id, keys)
        return fetched.loggedIn
    }

    private fun loadDictionary(job: Job): Boolean {
        if (client.cookie == null) {
            job.session(false)
            return false
        }
        job.phase("dictionary")
        val dictionary =
            try {
                client.fetchDictionary()
            } catch (e: IOException) {
                unnamed(e)
            } catch (e: JacksonException) {
                unnamed(e)
            } catch (e: NumberFormatException) {
                unnamed(e)
            }
        dictionary?.let { tags.replace(it) }
        job.session(dictionary != null)
        return dictionary != null
    }

    /**
     * No dictionary, for the [reason] it was not had — the site not answering, a page that is not the one expected, an
     * id not a number: the tags keep the names they have, the job goes on.
     */
    private fun unnamed(reason: Exception): SiteDictionary? {
        log.warn("unable to load tag names: {}", reason.message)
        return null
    }

    companion object {
        /** The message of a job run without a cookie: the spoilers are not available. */
        const val NO_COOKIE = "noCookie"

        /** The message of a job whose cookie the site did not accept: the spoilers are not available. */
        const val COOKIE_REJECTED = "cookieRejected"

        /**
         * How far the whole catalogue is: the feed page by page, then the thread page of every game it found lacking
         * one; complete once a whole scrape came to its end. Read of what the job wrote as it went, nothing counted: it
         * is asked at every reading of the jobs.
         */
        fun progress(context: SourceContext): ScrapeProgress {
            val detailsTotal = context.jobState(DETAILS_TOTAL)?.toIntOrNull()
            return when {
                context.jobState(FEED_DONE) != "true" && context.jobState(NEXT_PAGE) != null -> {
                    val next = context.jobState(NEXT_PAGE)?.toIntOrNull() ?: 1
                    val total = context.jobState(TOTAL_PAGES)?.toIntOrNull() ?: next
                    ScrapeProgress("feed", next - 1, total, complete = false)
                }
                detailsTotal != null -> {
                    val done = context.jobState(DETAILS_DONE)?.toIntOrNull() ?: 0
                    ScrapeProgress("details", done, detailsTotal, complete = false)
                }
                context.jobState(COMPLETE) == "true" -> ScrapeProgress("details", 0, 0, complete = true)
                else -> ScrapeProgress("none", 0, 0, complete = false)
            }
        }

        /** How far back the quick update reaches for games still lacking a thread page. */
        private val RECENT = Duration.ofDays(7)

        /** Pages read from the top after the whole feed, for the updates that came out meanwhile. */
        private const val CATCH_UP_PAGES = 50

        /** Thread pages between the encodings and retrainings of the whole scrape. */
        private const val CHECKPOINT = 300

        private const val NEXT_PAGE = "nextPage"
        private const val TOTAL_PAGES = "totalPages"
        private const val FEED_DONE = "feedDone"
        private const val DETAILS_TOTAL = "detailsTotal"
        private const val DETAILS_DONE = "detailsDone"
        private const val COMPLETE = "complete"

        private const val FORBIDDEN = 403
        private const val NOT_FOUND = 404
        private const val GONE = 410
    }
}
