package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL

/**
 * WHEN THE USER'S WORD ON A NORMALIZED WORK LAST CHANGED, the work's own dates in the dictionaries (owner, 2026-11-21:
 * "a work has the date it was last changed"): of every kind of it ([WorkDatum]) — its answers on values and fields, its
 * grade and mark of interest, the items it is of (merged, taken out, in [WorkMembership]'s transaction), the authors
 * and series it is of and what they hold ([WorkGroupDates]) — and of any of them the date the index of the list writes
 * its items anew by ([NORMALIZED_WORK.CHANGED_AT]).
 */
class WorkChanges(private val db: DSLContext) {

    /** The [datum] of the works of the [items] changed [at]. */
    fun changed(items: Collection<ItemKey>, datum: WorkDatum, at: Instant) =
        items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            ids.distinct().chunked(BATCH).forEach { chunk ->
                val works =
                    db.select(SITE_WORK.NORMALIZED)
                        .from(SITE_WORK)
                        .where(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, chunk))
                        .fetch { it.value1()!! }
                changed(db, works, datum, at)
            }
        }

    /** The [datum] of the normalized [works] changed [at]. */
    fun worksChanged(works: Collection<Long>, datum: WorkDatum, at: Instant) =
        works.distinct().chunked(BATCH).forEach { changed(db, it, datum, at) }

    /**
     * The next [limit] normalized works of items of the [sources] whose items wait to be asked to be written to the
     * index of the list anew, the user's word on them changed after it was last asked, the one waiting longest first:
     * by the index of their waiting.
     */
    fun waiting(sources: Collection<String>, limit: Int): List<Long> =
        db.select(NORMALIZED_WORK.ID)
            .from(NORMALIZED_WORK)
            .where(NORMALIZED_WORK.LISTING_WAITS.isNotNull, ofSources(sources))
            .orderBy(NORMALIZED_WORK.LISTING_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! }

    /** The documents of the items of the normalized [works] asked to be written anew, of what the works were [at]. */
    fun listed(works: Collection<Long>, at: Instant) =
        works.distinct().chunked(BATCH).forEach { chunk ->
            db.update(NORMALIZED_WORK)
                .set(NORMALIZED_WORK.LISTED_AT, at)
                .where(NORMALIZED_WORK.ID.oneOf(chunk))
                .execute()
        }

    /** The works having an item of one of the [sources]. */
    private fun ofSources(sources: Collection<String>): Condition =
        DSL.exists(
            DSL.selectOne()
                .from(SITE_WORK)
                .where(SITE_WORK.NORMALIZED.eq(NORMALIZED_WORK.ID), SITE_WORK.SOURCE.oneOf(sources))
        )

    /**
     * Of the items [ids] of the [source] — of every item of it when null — the date every kind of the user's word on
     * its work last changed. Collect the items whose works await relisting in [awaitingListing] in the same read.
     */
    fun ofItems(
        source: String,
        ids: Collection<Long>?,
        awaitingListing: MutableSet<Long>? = null,
    ): Map<Long, Map<WorkDatum, Instant>> {
        val out = HashMap<Long, Map<WorkDatum, Instant>>()
        fun read(condition: Condition) =
            db.select(listOf(SITE_WORK.ITEM, NORMALIZED_WORK.LISTING_WAITS) + COLUMNS.values)
                .from(SITE_WORK)
                .join(NORMALIZED_WORK)
                .on(NORMALIZED_WORK.ID.eq(SITE_WORK.NORMALIZED))
                .where(condition, NORMALIZED_WORK.CHANGED_AT.isNotNull)
                .fetch { r ->
                    val id = r.get(SITE_WORK.ITEM)!!
                    if (r.get(NORMALIZED_WORK.LISTING_WAITS) != null) awaitingListing?.add(id)
                    out[id] =
                        COLUMNS.entries.mapNotNull { (datum, column) -> r.get(column)?.let { datum to it } }.toMap()
                }
        if (ids == null) read(SITE_WORK.SOURCE.eq(source))
        else
            ids.distinct().chunked(BATCH).forEach { read(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, it)) }
        return out
    }

    companion object {
        /** The items asked of by one statement: its length, not a meaning. */
        private const val BATCH = 1000

        /** The column of the date of every kind of the user's word on a work. */
        private val COLUMNS: Map<WorkDatum, Field<Instant?>> =
            mapOf(
                WorkDatum.USER_VALUE_ANSWERS to NORMALIZED_WORK.ANSWERS_AT,
                WorkDatum.USER_GRADES_AND_INTEREST to NORMALIZED_WORK.GRADES_AT,
                WorkDatum.WORK_ITEMS to NORMALIZED_WORK.MEMBERS_AT,
                WorkDatum.WORK_AUTHORS_AND_SERIES to NORMALIZED_WORK.GROUPS_AT,
            )

        /** The [datum] of the [works] changed [at], within the transaction [tx]. */
        fun changed(tx: DSLContext, works: Collection<Long>, datum: WorkDatum, at: Instant) {
            if (works.isEmpty()) return
            val column = requireNotNull(COLUMNS[datum]) { "$datum is no kind of the user's word on a work" }
            tx.update(NORMALIZED_WORK)
                .set(NORMALIZED_WORK.CHANGED_AT, at)
                .set(column, at)
                .where(NORMALIZED_WORK.ID.oneOf(works.distinct()))
                .execute()
        }
    }
}
