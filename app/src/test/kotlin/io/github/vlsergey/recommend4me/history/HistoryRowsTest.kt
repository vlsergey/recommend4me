package io.github.vlsergey.recommend4me.history

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_INTEREST
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_RATING
import io.github.vlsergey.recommend4me.interest.Interest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir

/**
 * The user's history a page at a time, chosen in the database: the newest first, of one moment a mark before a grade,
 * every row once across the pages, a page going on from where the one before ended — the date whole.
 */
class HistoryRowsTest {
    @TempDir lateinit var folder: Path

    @Test
    fun `pages of the grades and the marks, the newest first, each row once`() =
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { db ->
            val works = WorkRepository(db.dsl)
            val now = Instant.parse("2026-11-28T10:00:00.123456789Z")
            val w = (1..4L).map { works.of(ItemKey("ficbook", it), now) }
            fun grade(work: Long, item: Long, version: String, grade: Int, at: Instant) =
                db.dsl
                    .insertInto(WORK_RATING)
                    .set(WORK_RATING.WORK, work)
                    .set(WORK_RATING.SOURCE, "ficbook")
                    .set(WORK_RATING.ITEM, item)
                    .set(WORK_RATING.VERSION, version)
                    .set(WORK_RATING.GRADE, grade)
                    .set(WORK_RATING.RATED_AT, at)
                    .execute()
            fun mark(work: Long, at: Instant) =
                db.dsl
                    .insertInto(WORK_INTEREST)
                    .set(WORK_INTEREST.WORK, work)
                    .set(WORK_INTEREST.LEVEL, Interest.INTERESTING.toShort())
                    .set(WORK_INTEREST.MARKED_AT, at)
                    .execute()
            // Of one moment, to its last digit: two grades and a mark
            grade(w[0], 1, "a", 4, now)
            grade(w[1], 2, "b", 5, now)
            mark(w[2], now)
            grade(w[3], 4, "c", 3, now.minusSeconds(60))
            mark(w[0], now.plusSeconds(60))

            val rows = HistoryRows(db.dsl)
            val all = rows.page(null, 10)
            assertEquals(
                listOf("mark ${w[0]}", "mark ${w[2]}", "grade ${w[1]}", "grade ${w[0]}", "grade ${w[3]}"),
                all.map { (if (it.grade == null) "mark " else "grade ") + it.work },
            )
            // Two at a time, each going on from where the one before ended: every row once, in the same order
            val paged = ArrayList<HistoryRow>()
            var after: HistoryCursor? = null
            repeat(3) {
                val page = rows.page(after, 2)
                paged += page
                after = HistoryCursor.parse(page.last().cursor.toString())
            }
            assertEquals(all, paged)
            assertEquals(emptyList(), rows.page(after, 2))
            assertNull(HistoryCursor.parse("not a cursor"))
            // A grade of no item, a kind of neither: no cursor, not a failure of the page
            assertNull(HistoryCursor.parse("2026-11-28T10:00:00Z|0|5|||"))
            assertNull(HistoryCursor.parse("2026-11-28T10:00:00Z|7|5|||"))
        }
}
