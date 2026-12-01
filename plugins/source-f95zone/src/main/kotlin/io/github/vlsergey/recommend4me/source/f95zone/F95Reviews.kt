package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.Begun
import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.source.SourceContext
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(F95Reviews::class.java)

/**
 * Reads the reviews of every game with reviews, in the background — A BATCH, NOT A LOOP (as the pictures' downloads):
 * begun as there may be some to read ([begin]: the start, a thread page written), it reads while games wait — the
 * graded first, then the rest from the top of the recommendations down; a game again when its thread header counts more
 * reviews than were read — and ends. Pages come newest first, so a game read before is read only until a page brings
 * nothing new. The requests share the client's pause with every other request to the site. A game that failed waits
 * [RETRY_AFTER] before it is read again, at a batch begun after that.
 */
class F95Reviews(private val context: SourceContext, private val client: F95Client, private val queue: ReviewQueue) {

    /** The batch as begun by the application's background ([SourceContext.inBackground]); none while none runs. */
    @Volatile private var begun: Begun? = null

    /** Asked again while the batch runs: it looks for games again before it ends. */
    @Volatile private var askedAgain = false

    @Volatile private var stopping = false

    private val guard = Any()

    /** The batch begun, unless it runs: then it looks for games again before it ends. */
    fun begin() =
        synchronized(guard) {
            when {
                stopping -> Unit
                begun != null -> askedAgain = true
                else -> begun = context.inBackground("f95-reviews") { readAll() }
            }
        }

    /**
     * The games waiting read, round after round, while some wait — and again while asked meanwhile. The boundary of the
     * background: whatever ends the batch is logged, never lost with its thread.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun readAll() {
        try {
            do {
                askedAgain = false
                val progress = LoggedProgress(log, "the reviews of the games read", queue.countPending().toLong())
                while (!stopping && round(progress)) continue
                progress.endedIfLong()
            } while (askedAgain && !stopping)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (e: Exception) {
            log.error("reading the reviews stopped", e)
        } finally {
            synchronized(guard) { begun = null }
        }
    }

    /**
     * One round of the queue: a [BATCH] of the games waiting read, each told to the [progress]; false of none waiting.
     */
    private fun round(progress: LoggedProgress): Boolean {
        val pending = queue.pending(Instant.now().minus(RETRY_AFTER)).associateBy { it.itemId }
        if (pending.isEmpty()) return false
        // The games waiting alone put in the user's order, by their numbers: never every game read to pick from
        val batch = context.inOrder(pending.keys).take(BATCH).map { pending.getValue(it) }
        for (game in batch) {
            if (stopping) break
            readGame(game)
            progress.advance()
        }
        return true
    }

    /**
     * Reads the reviews of one game of the queue and marks them read; a failure marks them tried. A boundary: one game
     * that fails — the site, the database — must not stop the queue, so whatever it throws is logged.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun readGame(game: PendingReviews) {
        val id = game.itemId
        val thread = game.thread
        val counted = game.counted
        try {
            read(id, thread, game.readBefore)
            queue.markFetched(id, counted, Instant.now())
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            log.warn("reviews of thread {} were not read: {}", thread, e.message)
            runCatching { queue.markFetched(id, null, Instant.now()) }
        }
    }

    /**
     * Reads the pages of the game [id], of the site's [thread], newest first; a game read to the end before stops at a
     * page of nothing new.
     */
    private fun read(id: Long, thread: Long, readBefore: Boolean) {
        val known = context.items.reviewIds(id)
        var page = 1
        var last = 1
        while (page <= last && !stopping) {
            val parsed = ReviewPageParser.parse(client.fetchReviews(thread, page))
            save(id, parsed)
            last = parsed.lastPage
            if (parsed.reviews.isEmpty() || (readBefore && parsed.reviews.all { it.reviewId.toString() in known }))
                break
            page++
        }
    }

    fun save(id: Long, page: ReviewPage) {
        context.items.saveReviews(
            id,
            page.reviews.map { r ->
                ReviewData(r.reviewId.toString(), r.author, r.stars, r.content, r.postedAt?.toInstant())
            },
        )
    }

    fun stop() {
        stopping = true
        begun?.interrupt()
    }

    companion object {
        private const val BATCH = 50
        private val RETRY_AFTER: Duration = Duration.ofDays(1)
    }
}
