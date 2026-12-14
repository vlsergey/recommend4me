package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.worklist.ItemCursor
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
 * chapters' texts, its reviews, its pictures analysed — the date its write gave it, and of any of them the date the
 * index of the list writes it anew by ([ITEM.CHANGED_AT]). The index of the list brings the dates into the documents,
 * and the stages of the tasks over the works take the works by the kinds they read
 * ([io.github.vlsergey.recommend4me.worklist.StagePortions]).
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
    fun of(ids: Collection<Long>?): Map<Long, Map<WorkDatum, Long>> {
        val out = HashMap<Long, Map<WorkDatum, Long>>()
        fun read(condition: Condition) =
            db.select(listOf(ITEM.INTERNAL_ID) + COLUMNS.values)
                .from(ITEM)
                .where(condition, ITEM.CHANGED_AT.isNotNull)
                .fetch { r ->
                    out[r.get(ITEM.INTERNAL_ID)!!] =
                        COLUMNS.entries
                            .mapNotNull { (datum, column) -> r.get(column)?.let { datum to it.toEpochMilli() } }
                            .toMap()
                }
        if (ids == null) read(DSL.noCondition())
        else ids.distinct().chunked(BATCH).forEach { read(ITEM.INTERNAL_ID.oneOf(it)) }
        return out
    }

    /**
     * The next [limit] items after the [cursor] — of none, from the first — in the order of their changes: by the date,
     * the items of none first, then by the key; each as the cursor after it. By the index of the dates and the keys.
     */
    fun after(cursor: ItemCursor?, limit: Int): List<ItemCursor> =
        db.select(ITEM.INTERNAL_ID, ITEM.CHANGED_AT)
            .from(ITEM)
            .where(afterCursor(cursor))
            .orderBy(ITEM.CHANGED_AT.asc().nullsFirst(), ITEM.INTERNAL_ID.asc())
            .limit(limit)
            .fetch { ItemCursor(it.value2(), it.value1()!!) }

    /**
     * How many items are after the [cursor] in the order of their changes: what a writing of the index of the list has
     * left, counted once as it begins, the total its progress is told by.
     */
    fun left(cursor: ItemCursor?): Long = db.fetchCount(ITEM, afterCursor(cursor)).toLong()

    /** The items after the [cursor] in the order of their changes: of none, every item. */
    private fun afterCursor(cursor: ItemCursor?): Condition {
        val at = ITEM.CHANGED_AT
        return when {
            cursor == null -> DSL.noCondition()
            cursor.at == null -> at.isNull.and(ITEM.INTERNAL_ID.gt(cursor.id)).or(at.isNotNull)
            // A range of the index of the dates the reading begins at, not a pass of every item before the cursor
            else -> at.ge(cursor.at).and(at.gt(cursor.at).or(ITEM.INTERNAL_ID.gt(cursor.id)))
        }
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
            )

        fun columnOf(datum: WorkDatum): Field<Instant?> =
            requireNotNull(COLUMNS[datum]) { "$datum is no kind of an item's own data" }
    }
}
