package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.TypeLinkRepository.Companion.DIFFERENT
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_WORK_RELATION
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * The user's word on two normalized works that stay two, in the dictionaries: different works, or related of a kind (a
 * translation, a part). A pair is kept the smaller id first ([pair]).
 */
class WorkRelations(private val db: DSLContext) {

    /** The user's word on the two works, in place of the one before. */
    fun say(a: Long, b: Long, kind: String, now: Instant) {
        val (first, second) = pair(a, b)
        val r = NORMALIZED_WORK_RELATION
        db.insertInto(r)
            .set(r.FIRST_WORK, first)
            .set(r.OTHER_WORK, second)
            .set(r.KIND, kind)
            .set(r.SAID_AT, now)
            .onDuplicateKeyUpdate()
            .set(r.KIND, kind)
            .set(r.SAID_AT, now)
            .execute()
    }

    /** The word on the two works taken back. */
    fun takeBack(a: Long, b: Long) {
        val (first, second) = pair(a, b)
        val r = NORMALIZED_WORK_RELATION
        db.deleteFrom(r).where(r.FIRST_WORK.eq(first), r.OTHER_WORK.eq(second)).execute()
    }

    /** The word on the two works; none when there is none. */
    fun word(a: Long, b: Long): String? {
        val (first, second) = pair(a, b)
        val r = NORMALIZED_WORK_RELATION
        return db.select(r.KIND).from(r).where(r.FIRST_WORK.eq(first), r.OTHER_WORK.eq(second)).fetchOne()?.value1()
    }

    /**
     * The words "different" waiting to be checked against the series of their works — said after they were last
     * checked, or never checked —, the one waiting longest first, [limit] at most: the pairs of works.
     */
    fun seriesCheckWaits(limit: Int): List<Pair<Long, Long>> {
        val r = NORMALIZED_WORK_RELATION
        return db.select(r.FIRST_WORK, r.OTHER_WORK)
            .from(r)
            .where(r.SERIES_CHECK_WAITS.isNotNull)
            .orderBy(r.SERIES_CHECK_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! to it.value2()!! }
    }

    /** The words on the [pairs] of works checked against their series as they were [at]. */
    fun seriesChecked(pairs: Collection<Pair<Long, Long>>, at: Instant) {
        val r = NORMALIZED_WORK_RELATION
        pairs.chunked(BATCH).forEach { chunk ->
            db.update(r)
                .set(r.SERIES_CHECKED_AT, at)
                .where(DSL.row(r.FIRST_WORK, r.OTHER_WORK).`in`(chunk.map { (a, b) -> DSL.row(a, b) }))
                .execute()
        }
    }

    /** The [works] of another series now: the words "different" on them to be checked again. */
    fun seriesChanged(works: Collection<Long>) {
        val r = NORMALIZED_WORK_RELATION
        works.distinct().chunked(BATCH).forEach { chunk ->
            listOf(r.FIRST_WORK, r.OTHER_WORK).forEach { by ->
                db.update(r).setNull(r.SERIES_CHECKED_AT).where(by.oneOf(chunk), r.KIND.eq(DIFFERENT)).execute()
            }
        }
    }

    fun wordsOf(pairs: Collection<Pair<Long, Long>>): Map<Pair<Long, Long>, String> {
        val r = NORMALIZED_WORK_RELATION
        val wanted = pairs.map { (a, b) -> pair(a, b) }.toSet()
        // By the first works, a list of single keys — H2 walks the whole table for a chain of "or" —, the pairs picked
        return wanted
            .map { it.first }
            .distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(r.FIRST_WORK, r.OTHER_WORK, r.KIND).from(r).where(r.FIRST_WORK.oneOf(chunk)).fetch {
                    (it.value1()!! to it.value2()!!) to it.value3()!!
                }
            }
            .filter { it.first in wanted }
            .toMap()
    }

    /** Every word on two works, the smaller id first. */
    fun words(): Map<Pair<Long, Long>, String> {
        val r = NORMALIZED_WORK_RELATION
        return db.select(r.FIRST_WORK, r.OTHER_WORK, r.KIND)
            .from(r)
            .fetchMap({ it.value1()!! to it.value2()!! }, { it.value3()!! })
    }

    companion object {
        /** The pairs asked for by one query at most: a list of keys in a query, not a meaning. */
        private const val BATCH = 200

        /** The two works in the order a word on them is kept: the smaller id first. */
        fun pair(a: Long, b: Long): Pair<Long, Long> = if (a <= b) a to b else b to a
    }
}
