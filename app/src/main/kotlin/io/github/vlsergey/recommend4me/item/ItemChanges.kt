package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL

/**
 * WHEN WHAT AN ITEM IS MADE OF LAST CHANGED, in the source's database (owner, 2026-11-21: "why name them and keep the
 * names at all? the index has the date it was last built, a work the date it was last changed"; "a self-evident
 * decomposition of dependencies"): of every outer kind of its data ([WorkDatum]) — what the site says of it, its
 * chapters' texts, its reviews, its pictures analysed, what is made of it alone ([SiteItemStage]) — the date its write
 * gave it, and of any of them the date the index of the list writes it anew by ([ITEM.CHANGED_AT]). The index of the
 * list brings the dates into the documents, and the stages of the tasks over the works take the works by the kinds they
 * read ([io.github.vlsergey.recommend4me.worklist.StagePortions]).
 */
class ItemChanges(private val db: DSLContext) {
    /** The [datum] of the items [ids] changed [at]. */
    fun changed(ids: Collection<Long>, datum: WorkDatum, at: Instant) {
        val column = columnOf(datum)
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(ITEM).set(ITEM.CHANGED_AT, at).set(column, at).where(ITEM.INTERNAL_ID.oneOf(chunk)).execute()
        }
    }

    /**
     * Of the items [ids] — of every item when null — the date every outer kind of their data last changed,
     * milliseconds; a kind never dated left out.
     */
    fun of(ids: Collection<Long>?): Map<Long, Map<WorkDatum, Instant>> {
        val out = HashMap<Long, Map<WorkDatum, Instant>>()
        fun read(condition: Condition) =
            db.select(listOf(ITEM.INTERNAL_ID) + COLUMNS.values)
                .from(ITEM)
                .where(condition, ITEM.CHANGED_AT.isNotNull)
                .fetch { r ->
                    out[r.get(ITEM.INTERNAL_ID)!!] =
                        COLUMNS.entries.mapNotNull { (datum, column) -> r.get(column)?.let { datum to it } }.toMap()
                }
        if (ids == null) read(DSL.noCondition())
        else ids.distinct().chunked(BATCH).forEach { read(ITEM.INTERNAL_ID.oneOf(it)) }
        return out
    }

    /**
     * The next [limit] items waiting to be written to the index of the list — changed after it wrote them, never
     * written, or asked to be written anew ([relist]) —, the one waiting longest first: by the index of their waiting.
     */
    fun waiting(limit: Int): List<Long> =
        db.select(ITEM.INTERNAL_ID)
            .from(ITEM)
            .where(ITEM.LISTING_WAITS.isNotNull)
            .orderBy(ITEM.LISTING_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! }

    /**
     * How many items wait to be written to the index of the list: what a writing has left, counted once as it begins,
     * the total its progress is told by.
     */
    fun waitingCount(): Long = db.fetchCount(ITEM, ITEM.LISTING_WAITS.isNotNull).toLong()

    /** The documents of the items [ids] written to the index of the list of what they were [at]. */
    fun listed(ids: Collection<Long>, at: Instant) =
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(ITEM).set(ITEM.LISTED_AT, at).where(ITEM.INTERNAL_ID.oneOf(chunk)).execute()
        }

    /**
     * The documents of the items [ids] to be written anew, whatever their own dates — to the index of the list, waiting
     * since their change as never written, and of the search, by the date their values changed [at]: what their works
     * or the dictionaries they are drafted by changed.
     */
    fun relist(ids: Collection<Long>, at: Instant) =
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(ITEM)
                .setNull(ITEM.LISTED_AT)
                .set(ITEM.VALUES_AT, at)
                .where(ITEM.INTERNAL_ID.oneOf(chunk))
                .execute()
        }

    private companion object {
        /** The items written by one statement: its length, not a meaning. */
        const val BATCH = 1000

        /** The column of the date of every outer kind of an item's own data. */
        val COLUMNS: Map<WorkDatum, Field<Instant?>> =
            mapOf(
                WorkDatum.ITEM_TEXT_FIELDS to ITEM.TEXT_FIELDS_AT,
                WorkDatum.ITEM_OTHER_FIELDS to ITEM.DATA_AT,
                WorkDatum.ITEM_CHAPTER_TEXTS to ITEM.CHAPTERS_AT,
                WorkDatum.ITEM_REVIEWS to ITEM.REVIEWS_AT,
                WorkDatum.ITEM_PICTURE_ANALYSES to ITEM.PICTURES_AT,
                WorkDatum.TEXT_FIELD_VECTORS to ITEM.TEXT_FIELD_VECTORS_AT,
                WorkDatum.CAST_NAME_VECTORS to ITEM.CAST_NAME_VECTORS_AT,
                WorkDatum.SET_VECTORS to ITEM.SET_VECTORS_AT,
            )

        fun columnOf(datum: WorkDatum): Field<Instant?> =
            requireNotNull(COLUMNS[datum]) { "$datum is no kind of an item's own data" }
    }
}
