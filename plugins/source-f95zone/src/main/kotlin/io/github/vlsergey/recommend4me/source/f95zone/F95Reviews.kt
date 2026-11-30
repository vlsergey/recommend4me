package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.Begun
import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.source.SourceContext
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(F95Reviews::class.java)

/**
 * Reads the reviews of every game with reviews, in the background, without end: the graded games first, then the rest
 * from the top of the recommendations down; a game again when its thread header counts more reviews than were read.
 * Pages come newest first, so a game read before is read only until a page brings nothing new. The requests share the
 * client's pause with every other request to the site.
 */
class F95Reviews(private val context: SourceContext, private val client: F95Client, private val queue: ReviewQueue) {

    /** The loop as begun by the application's background ([SourceContext.inBackground]); none before [start]. */
    @Volatile private var begun: Begun? = null

    @Volatile private var stopping = false

    // The boundary of the background thread: whatever ends the loop is logged, never lost with its thread
    @Suppress("TooGenericExceptionCaught")
    fun start() {
        begun =
            context.inBackground("f95-reviews") {
                try {
                    loop()
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                } catch (e: Exception) {
                    log.error("reading the reviews stopped", e)
                }
            }
    }

    /**
     * The queue read round after round till the application stops. A boundary of every round: one that fails — the
     * database not answering while a long start holds it, the site — is logged and tried again after a [PAUSE], the
     * loop never left for it (a round failing at the start left the reviews unread till the next start).
     */
    @Suppress("TooGenericExceptionCaught")
    private fun loop() {
        var done = 0
        while (!stopping) {
            try {
                done = round(done)
            } catch (e: InterruptedException) {
                throw e
            } catch (e: Exception) {
                log.warn("a round of the reviews failed, tried again in {}: {}", PAUSE, e.message)
                Thread.sleep(PAUSE.toMillis())
            }
        }
    }

    /**
     * One round of the queue: a [BATCH] of the games waiting read, or a wait of [IDLE] of none; the games read so far.
     */
    private fun round(readBefore: Int): Int {
        var done = readBefore
        val pending = queue.pending(Instant.now().minus(RETRY_AFTER)).associateBy { it.itemId }
        if (pending.isEmpty()) Thread.sleep(IDLE.toMillis())
        // The games waiting alone put in the user's order, by their numbers: never every game read to pick from
        val batch = context.inOrder(pending.keys).take(BATCH).map { pending.getValue(it) }
        for (game in batch) {
            if (stopping) break
            readGame(game)
            if (++done % LOG_EVERY == 0) log.info("reviews of {} games read, {} games wait", done, queue.countPending())
        }
        return done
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
        private const val LOG_EVERY = 50
        private val RETRY_AFTER: Duration = Duration.ofDays(1)
        private val IDLE: Duration = Duration.ofMinutes(10)

        /** The wait after a round that failed before the next. */
        private val PAUSE: Duration = Duration.ofMinutes(1)
    }
}
