package io.github.vlsergey.recommend4me.history

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_INTEREST
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_RATING
import java.time.Instant
import java.time.format.DateTimeParseException
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * A grade or a mark of interest of the user's history: when; of a grade, the item it was given through, its version and
 * the grade; of a mark, its level of interest ([io.github.vlsergey.recommend4me.interest.Interest.LEVELS]).
 */
data class HistoryRow(
    val at: Instant,
    val work: Long,
    val grade: Graded? = null,
    val interest: Int? = null,
) {
    /** A grade: the item it was given through, the version of it, the grade. */
    data class Graded(val source: String, val item: Long, val version: String, val grade: Int)

    /** Where the history goes on after it. */
    val cursor: HistoryCursor
        get() =
            HistoryCursor(at, if (grade == null) INTEREST else GRADE, work, grade?.source, grade?.item, grade?.version)
}

/**
 * Where a page of the history ends, in its order — the newest first; of one moment a mark before a grade, then by the
 * work, the source, the item and the version, each the greatest first: the date whole, to its last digit.
 */
data class HistoryCursor(
    val at: Instant,
    val kind: Int,
    val work: Long,
    val source: String?,
    val item: Long?,
    val version: String?,
) {
    override fun toString() =
        listOf(at.toString(), kind, work, source.orEmpty(), item ?: "", version.orEmpty()).joinToString("|")

    companion object {
        private const val PARTS = 6

        /**
         * The cursor told by [toString]; null of none, or of a text that is not one — a kind of neither, a grade of no
         * item.
         */
        fun parse(text: String?): HistoryCursor? {
            val parts = text?.split("|", limit = PARTS)?.takeIf { it.size == PARTS } ?: return null
            val (at, kind, work) = parts
            val (source, item, version) = parts.drop(PARTS / 2)
            val cursor =
                try {
                    HistoryCursor(
                        Instant.parse(at),
                        kind.toInt(),
                        work.toLong(),
                        source.ifEmpty { null },
                        item.toLongOrNull(),
                        version.takeIf { kind.toInt() == GRADE },
                    )
                } catch (_: DateTimeParseException) {
                    null
                } catch (_: NumberFormatException) {
                    null
                }
            return cursor?.takeIf {
                it.kind == INTEREST || (it.kind == GRADE && it.source != null && it.item != null)
            }
        }
    }
}

/** The order of the two kinds of one moment: a mark before a grade. */
private const val GRADE = 0
private const val INTEREST = 1

/**
 * THE USER'S HISTORY, A PAGE AT A TIME CHOSEN IN THE DATABASE: every grade and mark of interest as it stands, of every
 * work, the newest first — each kind's next rows after the cursor, in its order and its limit, in SQL, the two merged
 * and cut to the limit. Never every grade and mark read to show the latest.
 */
class HistoryRows(private val db: DSLContext) {

    /** The [limit] rows of the history after [after], from its beginning when null. */
    fun page(after: HistoryCursor?, limit: Int): List<HistoryRow> =
        (grades(after, limit) + marks(after, limit)).sortedWith(ORDER).take(limit)

    private fun grades(after: HistoryCursor?, limit: Int): List<HistoryRow> {
        val r = WORK_RATING
        val past: Condition =
            when {
                after == null -> DSL.noCondition()
                // A grade of the moment of a mark stands after it
                after.kind == INTEREST -> r.RATED_AT.le(after.at)
                else ->
                    DSL.row(r.RATED_AT, r.WORK, r.SOURCE, r.ITEM, r.VERSION)
                        .lt(after.at, after.work, after.source!!, after.item!!, after.version!!)
            }
        return db.select(r.RATED_AT, r.WORK, r.SOURCE, r.ITEM, r.VERSION, r.GRADE)
            .from(r)
            .where(r.GRADE.isNotNull, past)
            .orderBy(r.RATED_AT.desc(), r.WORK.desc(), r.SOURCE.desc(), r.ITEM.desc(), r.VERSION.desc())
            .limit(limit)
            .fetch {
                HistoryRow(
                    it.value1()!!,
                    it.value2()!!,
                    HistoryRow.Graded(it.value3()!!, it.value4()!!, it.value5()!!, it.value6()!!),
                )
            }
    }

    private fun marks(after: HistoryCursor?, limit: Int): List<HistoryRow> {
        val m = WORK_INTEREST
        val past: Condition =
            when {
                after == null -> DSL.noCondition()
                after.kind == INTEREST -> DSL.row(m.MARKED_AT, m.WORK).lt(after.at, after.work)
                else -> m.MARKED_AT.lt(after.at)
            }
        return db.select(m.MARKED_AT, m.WORK, m.LEVEL)
            .from(m)
            .where(past)
            .orderBy(m.MARKED_AT.desc(), m.WORK.desc())
            .limit(limit)
            .fetch { HistoryRow(it.value1()!!, it.value2()!!, interest = it.value3()!!.toInt()) }
    }

    private companion object {
        private val ORDER: Comparator<HistoryRow> =
            compareByDescending<HistoryRow> { it.at }
                .thenByDescending { it.cursor.kind }
                .thenByDescending { it.work }
                .thenByDescending { it.grade?.source }
                .thenByDescending { it.grade?.item }
                .thenByDescending { it.grade?.version }
    }
}
