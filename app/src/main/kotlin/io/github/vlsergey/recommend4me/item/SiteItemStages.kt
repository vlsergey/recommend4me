package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.Field

/**
 * WHAT IS MADE OF A SITE'S ITEM ALONE (owner, 2026-12-16: the vectors of the text fields "should listen to the original
 * events of the change of the sites' data", not to the index of the list): a work of the queue of a source, taking the
 * items by the dates of their own rows — when it last did an item ([done]), as its data were read, and when the data it
 * reads changed after, waiting between the two ([waits], V87, V88) —, telling what it made by an event of its own.
 */
enum class SiteItemStage(internal val done: Field<Instant?>, internal val waits: Field<Instant?>) {
    /** The vectors of the text fields: of the texts. */
    TEXT_FIELD_ENCODING(ITEM.TEXT_FIELDS_ENCODED_AT, ITEM.TEXT_FIELDS_ENCODING_WAITS),

    /** The vectors of the names of the cast: of its values, and of the line of its characters among its texts. */
    CAST_NAME_ENCODING(ITEM.CAST_NAMES_ENCODED_AT, ITEM.CAST_NAMES_ENCODING_WAITS),

    /** The vectors of the sets: of the reviews and of the pictures analysed. */
    SET_VECTOR_MAKING(ITEM.SETS_MADE_AT, ITEM.SETS_MAKING_WAITS),

    /** The title, facets and texts published by the site. */
    SITE_INDEXING(ITEM.SITE_INDEXED_AT, ITEM.SITE_INDEXING_WAITS),

    /** Only the texts of chapters. A new item without chapters has no document to write. */
    CHAPTER_INDEXING(ITEM.CHAPTER_INDEXED_AT, ITEM.CHAPTER_INDEXING_WAITS),
}

/** An item a [SiteItemStage] is to do: when it last did it, none of never. */
class DueItem(val id: Long, val done: Instant?)

/** The dates of the [SiteItemStage]s of the items of a source, in its database. */
class SiteItemStages(private val db: DSLContext) {
    /**
     * The next [n] items the [stage] is to do: those whose data changed after it did them — the one waiting longest
     * first —, then those it never did or did before the date it is [required] after (another encoder), the one done
     * longest ago first.
     */
    fun due(stage: SiteItemStage, n: Int, required: Instant): List<DueItem> {
        val changed =
            db.select(ITEM.INTERNAL_ID, stage.done)
                .from(ITEM)
                .where(stage.waits.isNotNull)
                .orderBy(stage.waits.asc())
                .limit(n)
                .fetch { DueItem(it.value1()!!, it.value2()) }
        if (changed.size >= n) return changed
        // New chapters wait by chapters_at even on their first write. Skip items with no chapters.
        val before = stage.done.lt(required)
        val older =
            db.select(ITEM.INTERNAL_ID, stage.done)
                .from(ITEM)
                .where(if (stage == SiteItemStage.CHAPTER_INDEXING) before else stage.done.isNull.or(before))
                .orderBy(stage.done.asc().nullsFirst())
                .limit(n)
                .fetch { DueItem(it.value1()!!, it.value2()) }
        return (changed + older).distinctBy { it.id }.take(n)
    }

    /** The items [ids] done by the [stage] of what they were [at]: a change of them meanwhile makes them wait again. */
    fun done(stage: SiteItemStage, ids: Collection<Long>, at: Instant) =
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(ITEM).set(stage.done, at).where(ITEM.INTERNAL_ID.oneOf(chunk)).execute()
        }

    private companion object {
        /** The items written by one statement: its length, not a meaning. */
        const val BATCH = 1000
    }
}
