package io.github.vlsergey.recommend4me.interest

import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_INTEREST
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** The user's word on how interesting a work is at all — its [level] of [Interest.LEVELS] —, and when it was said. */
data class InterestMark(val itemId: Long, val level: Int, val markedAt: Instant)

/**
 * The interest marks of the normalized works (in the dictionaries), one a work, as the items of one source see them.
 */
class InterestRepository(private val db: DSLContext, private val source: String, private val works: WorkRepository) {

    private fun workOf(itemId: Long, now: Instant) = works.of(ItemKey(source, itemId), now)

    fun mark(itemId: Long, level: Int, now: Instant) {
        require(level in Interest.LEVELS) { "no level of interest $level" }
        val i = WORK_INTEREST
        db.insertInto(i)
            .set(i.WORK, workOf(itemId, now))
            .set(i.LEVEL, level.toShort())
            .set(i.MARKED_AT, now)
            .onDuplicateKeyUpdate()
            .set(i.LEVEL, level.toShort())
            .set(i.MARKED_AT, now)
            .execute()
    }

    fun ofItem(itemId: Long): InterestMark? = seen(itemId).firstOrNull()

    /** Every mark the source's items have: item to mark. */
    fun all(): Map<Long, InterestMark> = seenOf(null).associateBy { it.itemId }

    /** The marks of the items [ids], by their keys a [BATCH] at a time: never every mark read to pick from. */
    fun ofItems(ids: Collection<Long>): Map<Long, InterestMark> =
        ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk -> seenOf(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, chunk)) }
            .associateBy { it.itemId }

    private fun seen(itemId: Long): List<InterestMark> =
        seenOf(SITE_WORK.SOURCE.eq(source).and(SITE_WORK.ITEM.eq(itemId)))

    /** The marks of the source's items [items] picks — the condition on the source among it —; of all when null. */
    private fun seenOf(items: Condition?): List<InterestMark> {
        val i = WORK_INTEREST
        return db.select(SITE_WORK.ITEM, i.LEVEL, i.MARKED_AT)
            .from(SITE_WORK)
            .join(i)
            .on(i.WORK.eq(SITE_WORK.NORMALIZED))
            .where(items ?: everyMarked())
            .fetch { InterestMark(it.value1()!!, it.value2()!!.toInt(), it.value3()!!) }
    }

    /**
     * The source's items of the marked works: looked up by their works, not every item of the source joined to the
     * marks (2026-11-23: a portion of the writing of the list's index read a million and a half items of ficbook so).
     */
    private fun everyMarked(): Condition {
        val marked = WORK_INTEREST.`as`("marked")
        return SITE_WORK.SOURCE.eq(source).and(SITE_WORK.NORMALIZED.`in`(DSL.select(marked.WORK).from(marked)))
    }

    private companion object {
        /** The ids asked for by their ids at most; of more, every mark of the source is read once and picked from. */
        const val BATCH = 1000
    }

    /** The mark of the work of the item taken back. */
    fun forget(itemId: Long) {
        db.deleteFrom(WORK_INTEREST).where(WORK_INTEREST.WORK.eq(workOf(itemId, Instant.now()))).execute()
    }
}
