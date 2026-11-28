package io.github.vlsergey.recommend4me.rating

import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_RATING
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

data class Rating(val itemId: Long, val version: String, val grade: Int, val ratedAt: Instant)

/** A grade of a work as it was given: through which item, at which version, and whether it stands. */
data class GivenRating(
    val key: ItemKey,
    val version: String,
    val grade: Int,
    val ratedAt: Instant,
    val current: Boolean,
)

/**
 * The user's grades, of the normalized works (in the dictionaries), as the items of one source see them. A grade is
 * given through an item at a version; every item of the work has it, at its own version while the grade stands — a work
 * has one such — and a new release of the item it was given through makes it a grade of before.
 */
class RatingRepository(private val db: DSLContext, private val source: String, private val works: WorkRepository) {

    private val through = SITE_WORK.`as`("through")

    /** The grades of the source's items by [condition], as [Rating]s of the item that sees them. */
    private fun seen(condition: Condition): List<Rating> {
        val r = WORK_RATING
        return db.select(SITE_WORK.ITEM, SITE_WORK.VERSION, r.VERSION, through.VERSION, r.GRADE, r.RATED_AT)
            .from(SITE_WORK)
            .join(r)
            .on(r.WORK.eq(SITE_WORK.NORMALIZED))
            .join(through)
            .on(through.SOURCE.eq(r.SOURCE), through.ITEM.eq(r.ITEM))
            .where(condition)
            .orderBy(SITE_WORK.ITEM, r.RATED_AT)
            .fetch {
                Rating(
                    it.value1()!!,
                    if (it.value3() == it.value4()) it.value2()!! else it.value3()!!,
                    it.value5()!!,
                    it.value6()!!,
                )
            }
    }

    /** The work of the item graded at the version it stands at, in place of the grade that stood. */
    fun rate(itemId: Long, version: String, grade: Int, now: Instant) {
        require(grade in Grades.RANGE) { "A grade is ${Grades.MIN}..${Grades.MAX}, not $grade" }
        val key = ItemKey(source, itemId)
        val work = works.of(key, now)
        works.setVersion(key, version)
        dropCurrent(work)
        val r = WORK_RATING
        db.insertInto(r)
            .set(r.WORK, work)
            .set(r.SOURCE, source)
            .set(r.ITEM, itemId)
            .set(r.VERSION, version)
            .set(r.GRADE, grade)
            .set(r.RATED_AT, now)
            .onDuplicateKeyUpdate()
            .set(r.GRADE, grade)
            .set(r.RATED_AT, now)
            .execute()
    }

    /**
     * The grade at the [version] taken back: the work's own of the version the item stands at, of a release before that
     * alone.
     */
    fun unrate(itemId: Long, version: String) {
        val key = ItemKey(source, itemId)
        val work = works.of(key, Instant.now())
        val r = WORK_RATING
        if (version == versionOf(itemId)) dropCurrent(work)
        else db.deleteFrom(r).where(r.WORK.eq(work), r.VERSION.eq(version)).execute()
    }

    private fun versionOf(itemId: Long): String? =
        db.select(SITE_WORK.VERSION)
            .from(SITE_WORK)
            .where(SITE_WORK.SOURCE.eq(source), SITE_WORK.ITEM.eq(itemId))
            .fetchOne()
            ?.value1()

    private fun dropCurrent(work: Long) {
        val r = WORK_RATING
        db.select(r.SOURCE, r.ITEM, r.VERSION)
            .from(r)
            .join(SITE_WORK)
            .on(SITE_WORK.SOURCE.eq(r.SOURCE), SITE_WORK.ITEM.eq(r.ITEM), SITE_WORK.VERSION.eq(r.VERSION))
            .where(r.WORK.eq(work))
            .fetch()
            .forEach {
                db.deleteFrom(r)
                    .where(r.WORK.eq(work), r.SOURCE.eq(it.value1()), r.ITEM.eq(it.value2()), r.VERSION.eq(it.value3()))
                    .execute()
            }
    }

    fun ofItem(itemId: Long): List<Rating> =
        seen(SITE_WORK.SOURCE.eq(source).and(SITE_WORK.ITEM.eq(itemId))).sortedByDescending { it.ratedAt }

    /** Every grade of the work of the item as it was given, the newest first. */
    fun given(itemId: Long): List<GivenRating> {
        val r = WORK_RATING
        val work = SITE_WORK.NORMALIZED
        return db.select(r.SOURCE, r.ITEM, r.VERSION, r.GRADE, r.RATED_AT, through.VERSION)
            .from(SITE_WORK)
            .join(r)
            .on(r.WORK.eq(work))
            .join(through)
            .on(through.SOURCE.eq(r.SOURCE), through.ITEM.eq(r.ITEM))
            .where(SITE_WORK.SOURCE.eq(source), SITE_WORK.ITEM.eq(itemId))
            .orderBy(r.RATED_AT.desc())
            .fetch {
                GivenRating(
                    ItemKey(it.value1()!!, it.value2()!!),
                    it.value3()!!,
                    it.value4()!!,
                    it.value5()!!,
                    it.value3() == it.value6(),
                )
            }
    }

    /**
     * Every grade of the source's items: the items of the graded works alone looked up by their works, not every item
     * of the source joined to the grades (2026-11-23: a portion of the writing of the list's index read a million and a
     * half items of ficbook so, 15 % of its time with the marks of interest).
     */
    fun all(): List<Rating> {
        val graded = WORK_RATING.`as`("graded")
        val works = DSL.select(graded.WORK).from(graded).where(graded.GRADE.isNotNull)
        val ofSource = SITE_WORK.SOURCE.eq(source).and(SITE_WORK.NORMALIZED.`in`(works))
        return seen(WORK_RATING.GRADE.isNotNull.and(ofSource))
    }

    /**
     * The grades of the items [ids]: by their ids up to a [BATCH] of them; of more, every grade read and picked from.
     */
    fun ofItems(ids: Collection<Long>): List<Rating> {
        val asked = ids.toHashSet()
        return if (asked.size > BATCH) all().filter { it.itemId in asked }
        else seen(WORK_RATING.GRADE.isNotNull.and(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, asked)))
    }

    fun gradedItems(): Set<Long> = all().mapTo(HashSet()) { it.itemId }

    /**
     * How many grades were given through the source's items, by the grade — a grade of a work once, through the item it
     * was given by: counted in the database.
     */
    fun gradeCounts(): Map<Int, Int> =
        db.select(WORK_RATING.GRADE, DSL.count())
            .from(WORK_RATING)
            .where(WORK_RATING.SOURCE.eq(source), WORK_RATING.GRADE.isNotNull)
            .groupBy(WORK_RATING.GRADE)
            .fetchMap({ it.value1()!! }, { it.value2()!! })

    private companion object {
        /** The ids asked for by their ids at most; of more, every grade of the source is read once and picked from. */
        const val BATCH = 1000
    }
}
