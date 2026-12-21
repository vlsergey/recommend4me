package io.github.vlsergey.recommend4me.source.f95zone

import java.time.Instant
import java.time.ZoneOffset
import org.jooq.DSLContext
import org.jooq.Record

/** Only automatic requests skip unavailable pages. A browser visit or an explicit download can restore them. */
internal const val AVAILABLE =
    "NOT EXISTS (SELECT 1 FROM ITEM_AVAILABILITY A WHERE A.ITEM_ID = I.INTERNAL_ID AND A.REASON IS NOT NULL)"

/** What is known of a game's thread page: see the f95_thread table. */
data class ThreadState(
    val detailsVersion: String?,
    private val loggedIn: Boolean?,
    private val outdated: Boolean,
    private val refusedVersion: String?,
    private val reviewCount: Int?,
    private val reviewsFetchedCount: Int?,
)

/**
 * The thread pages read, in the f95zone table of the source database: of which version, with a session or not, what the
 * page said; each by the application's number of its game (`ITEM.INTERNAL_ID`). The application's own tables of the
 * same database — `ITEM` — are read by name where a question needs both. The reviews the header counts are read by
 * [ReviewQueue], the prefixes kept by [F95Prefixes], the tags' names by [F95Tags].
 */
class F95Threads(private val db: DSLContext) {

    fun state(itemId: Long): ThreadState? =
        db.fetchOne("SELECT * FROM F95_THREAD WHERE ITEM_ID = ?", itemId)?.let(::state)

    private fun state(r: Record) =
        ThreadState(
            detailsVersion = r.get("DETAILS_VERSION", String::class.java),
            loggedIn = r.get("LOGGED_IN", Boolean::class.javaObjectType),
            outdated = r.get("DETAILS_OUTDATED", Boolean::class.javaObjectType) == true,
            refusedVersion = r.get("REFUSED_VERSION", String::class.java),
            reviewCount = r.get("REVIEW_COUNT", Int::class.javaObjectType),
            reviewsFetchedCount = r.get("REVIEWS_FETCHED_COUNT", Int::class.javaObjectType),
        )

    /** The thread page of the game read for [version]. */
    fun saveDetails(
        itemId: Long,
        version: String,
        loggedIn: Boolean,
        now: Instant,
        outdated: Boolean,
        threadTags: List<String>,
        reviewCount: Int?,
    ) {
        db.ensureThread(itemId)
        db.execute(
            "UPDATE F95_THREAD SET DETAILS_VERSION = ?, DETAILS_FETCHED_AT = ?, LOGGED_IN = ?, DETAILS_OUTDATED = ?, " +
                "REFUSED_VERSION = NULL, REFUSED_STATUS = NULL, THREAD_TAGS = ?, REVIEW_COUNT = ? WHERE ITEM_ID = ?",
            version,
            now.atOffset(ZoneOffset.UTC),
            loggedIn,
            outdated,
            threadTags.joinToString("\n"),
            reviewCount,
            itemId,
        )
    }

    /** A page kept before read again by a newer parser: what it says now, the version and session as they were. */
    fun saveParsed(itemId: Long, outdated: Boolean, threadTags: List<String>, reviewCount: Int?) {
        db.ensureThread(itemId)
        db.execute(
            "UPDATE F95_THREAD SET DETAILS_OUTDATED = ?, THREAD_TAGS = ?, REVIEW_COUNT = ? WHERE ITEM_ID = ?",
            outdated,
            threadTags.joinToString("\n"),
            reviewCount,
            itemId,
        )
    }

    /** The site refused the game's thread page ([status]) at its [version]: not asked for again until a new one. */
    fun markRefused(itemId: Long, version: String, status: Int) {
        db.ensureThread(itemId)
        db.execute(
            "UPDATE F95_THREAD SET REFUSED_VERSION = ?, REFUSED_STATUS = ? WHERE ITEM_ID = ?",
            version,
            status,
            itemId,
        )
    }

    /**
     * Games whose thread page was not read for the current version, or was read by a parser that missed something,
     * newest first, not refused at their version; with [includeGuestPages] also those read without a session; with
     * [since] only games updated since then.
     */
    fun needingDetails(includeGuestPages: Boolean, since: Instant? = null): List<Long> =
        db.fetch(
                "SELECT I.INTERNAL_ID FROM ITEM I LEFT JOIN F95_THREAD T ON T.ITEM_ID = I.INTERNAL_ID " +
                    "WHERE $AVAILABLE AND " +
                    "(T.DETAILS_VERSION IS NULL OR T.DETAILS_VERSION <> I.VERSION OR T.DETAILS_OUTDATED" +
                    (if (includeGuestPages) " OR T.LOGGED_IN = FALSE" else "") +
                    ") " +
                    "AND (T.REFUSED_VERSION IS NULL OR T.REFUSED_VERSION <> I.VERSION) " +
                    (if (since != null) "AND I.UPDATED_AT >= ? " else "") +
                    "ORDER BY I.UPDATED_AT DESC",
                *listOfNotNull(since?.atOffset(ZoneOffset.UTC)).toTypedArray(),
            )
            .map { it.get(0, Long::class.java) }

    /** The tag ids and the tag names of the thread page of every game that has both. */
    fun tagLists(): List<Pair<Long, List<String>>> =
        db.fetch("SELECT ITEM_ID, THREAD_TAGS FROM F95_THREAD WHERE THREAD_TAGS IS NOT NULL").map {
            it.get(0, Long::class.java) to it.get(1, String::class.java).split("\n").filter { s -> s.isNotBlank() }
        }
}

/** The row of a game's thread, made empty when there is none yet: every write of a thread updates it. */
internal fun DSLContext.ensureThread(itemId: Long) {
    execute(
        "INSERT INTO F95_THREAD (ITEM_ID) SELECT ? WHERE NOT EXISTS (SELECT 1 FROM F95_THREAD WHERE ITEM_ID = ?)",
        itemId,
        itemId,
    )
}
