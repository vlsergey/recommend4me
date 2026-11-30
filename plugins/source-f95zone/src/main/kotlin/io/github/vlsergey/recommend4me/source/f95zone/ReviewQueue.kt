package io.github.vlsergey.recommend4me.source.f95zone

import java.time.Instant
import java.time.ZoneOffset
import org.jooq.DSLContext

/**
 * A game whose reviews are to be read — the application's number of it [itemId], the site's of its thread [thread] —:
 * [counted] by its thread header; [readBefore] when they were once read to the end.
 */
data class PendingReviews(val itemId: Long, val thread: Long, val counted: Int, val readBefore: Boolean)

/**
 * The games whose reviews are to be read ([F95Reviews]): the thread header counts more reviews than were read. Kept in
 * the f95zone table of the threads, beside what their pages said ([F95Threads]).
 */
class ReviewQueue(private val db: DSLContext) {

    /** Games whose header counts more reviews than were read, not tried in the last while. */
    fun pending(retryAfter: Instant): List<PendingReviews> =
        db.fetch(
                "SELECT T.ITEM_ID, I.SITE_ID, T.REVIEW_COUNT, T.REVIEWS_FETCHED_COUNT FROM F95_THREAD T " +
                    "JOIN ITEM I ON I.INTERNAL_ID = T.ITEM_ID " +
                    "WHERE T.REVIEW_COUNT > COALESCE(T.REVIEWS_FETCHED_COUNT, 0) " +
                    "AND (T.REVIEWS_FETCHED_AT IS NULL OR T.REVIEWS_FETCHED_AT < ?)",
                retryAfter.atOffset(ZoneOffset.UTC),
            )
            .map {
                PendingReviews(
                    it.get("ITEM_ID", Long::class.java),
                    it.get("SITE_ID", String::class.java).toLong(),
                    it.get("REVIEW_COUNT", Int::class.java),
                    it.get("REVIEWS_FETCHED_COUNT") != null,
                )
            }

    fun markFetched(itemId: Long, counted: Int?, now: Instant) {
        db.ensureThread(itemId)
        db.execute(
            "UPDATE F95_THREAD SET REVIEWS_FETCHED_AT = ?, REVIEWS_FETCHED_COUNT = ? WHERE ITEM_ID = ?",
            now.atOffset(ZoneOffset.UTC),
            counted,
            itemId,
        )
    }

    fun countPending(): Int =
        db.fetchOne("SELECT COUNT(*) FROM F95_THREAD WHERE REVIEW_COUNT > COALESCE(REVIEWS_FETCHED_COUNT, 0)")!!.get(
            0,
            Int::class.java,
        )
}
