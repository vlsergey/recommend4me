package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.source.tables.references.PART
import io.github.vlsergey.recommend4me.text.TextForm
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE CHARACTERS AND THE WORDS OF THE KEPT TEXTS OF ONE SOURCE'S ITEMS, as they lie (owner, 2026-11-20: "such things
 * must just lie with the chapters, with no counting"): a part's counted as its text is written ([PartRepository.save]),
 * an item's every part's summed as its parts are written ([totalled]) — what a work's size is known by when its site
 * tells none ([io.github.vlsergey.recommend4me.size.SizeExamples]), and how the site counts its characters. Of an item
 * whole alone: a chapter on the site whose text is not kept leaves it of no counts — of author.today, whose chapters
 * are paid for after the first ones, the counts of the chapters read made a site counting as we do count 2.2 of ours of
 * every letter, and a work stating 1.44 million characters 110 thousand words, not its 216 thousand. Read, never
 * counted.
 */
class PartCounts(private val db: DSLContext, private val store: PartStore) {

    /**
     * The words and the characters of every part on the site of the item [itemId], summed, kept — none when a part on
     * the site has no text kept: the sum of some chapters is no size of the work.
     */
    fun totalled(itemId: Long) {
        val whole =
            !db.fetchExists(db.selectOne().from(PART).where(PART.ITEM_ID.eq(itemId), PART.CONTENT_HASH.isNull, onSite))
        val sum =
            if (!whole) null
            else
                db.select(DSL.sum(PART.WORDS), DSL.sum(PART.CHARS))
                    .from(PART)
                    .where(PART.ITEM_ID.eq(itemId), PART.CHARS.isNotNull, onSite)
                    .fetchOne()
        // The classes of the characters of every text of the item's, read of the store: an item's few
        val parts =
            if (!whole) emptyList()
            else
                db.select(PART.PART_ID)
                    .from(PART)
                    .where(PART.ITEM_ID.eq(itemId), PART.CONTENT_HASH.isNotNull, onSite)
                    .fetch(PART.PART_ID)
        val classes = IntArray(CharClasses.NAMES.size)
        // Counted as the site counts them: of the text as the site gave it
        store.texts(itemId.toString(), parts.filterNotNull(), TextForm.ORIGINAL).values.forEach { text ->
            CharClasses.of(text).forEachIndexed { k, v -> classes[k] += v }
        }
        val some = parts.isNotEmpty()
        val counts =
            listOf(sum?.value1()?.toInt(), sum?.value2()?.toInt()) +
                COLUMNS.indices.map { k ->
                    if (some) classes[k] else null
                }
        val kept =
            db.select(listOf(ITEM.TEXT_WORDS, ITEM.TEXT_CHARS) + COLUMNS)
                .from(ITEM)
                .where(ITEM.INTERNAL_ID.eq(itemId))
                .fetchOne()
                ?.intoList()
        // Written, and the item's date with them, only as they change: what the index of the list holds of it
        if (kept == null || kept == counts) return
        val now = Instant.now()
        var update =
            db.update(ITEM)
                .set(ITEM.TEXT_WORDS, counts[0])
                .set(ITEM.TEXT_CHARS, counts[1])
                .set(ITEM.CHANGED_AT, now)
                .set(ITEM.CHAPTERS_AT, now)
        COLUMNS.forEachIndexed { k, column -> update = update.set(column, counts[k + 2]) }
        update.where(ITEM.INTERNAL_ID.eq(itemId)).execute()
    }

    /**
     * The classes of the characters of the texts of the items [ids] — of every item when null — that have any
     * ([CharClasses]).
     */
    fun classes(ids: Collection<Long>?): Map<Long, IntArray> {
        val out = HashMap<Long, IntArray>()
        fun read(condition: org.jooq.Condition) =
            db.select(ITEM.INTERNAL_ID, *COLUMNS.toTypedArray())
                .from(ITEM)
                .where(condition, ITEM.TEXT_LETTERS_1.isNotNull)
                .fetchSize(STREAMED)
                .fetchLazy()
                .use { cursor ->
                    cursor.forEach { r ->
                        out[r.get(ITEM.INTERNAL_ID)!!] = IntArray(COLUMNS.size) { k -> r.get(COLUMNS[k]) ?: 0 }
                    }
                }
        if (ids == null) read(DSL.noCondition())
        else ids.distinct().chunked(BATCH).forEach { read(ITEM.INTERNAL_ID.oneOf(it)) }
        return out
    }

    /**
     * The words and the characters of the texts of the items [ids] that have any, as kept: by the table's key, a
     * thousand at a time.
     */
    fun counted(ids: Collection<Long>): Map<Long, Pair<Double, Double>> {
        val out = HashMap<Long, Pair<Double, Double>>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(ITEM.INTERNAL_ID, ITEM.TEXT_WORDS, ITEM.TEXT_CHARS)
                .from(ITEM)
                .where(ITEM.INTERNAL_ID.oneOf(chunk), ITEM.TEXT_CHARS.isNotNull)
                .fetch { put(out, it.value1()!!, it.value2(), it.value3()!!) }
        }
        return out
    }

    private fun put(out: MutableMap<Long, Pair<Double, Double>>, id: Long, words: Int?, chars: Int) {
        out[id] = (words ?: 0).toDouble() to chars.toDouble()
    }

    companion object {
        /**
         * The ids the index of the list keeps an item's words and characters of its kept texts by, among its numbers:
         * of every source alike.
         */
        const val WORDS_ID = "text.words"
        const val CHARS_ID = "text.chars"

        /** The id the index keeps the count of the class [k] of an item's characters by ([CharClasses.NAMES]). */
        fun classId(k: Int) = "text." + CharClasses.NAMES[k]

        /** The item's columns of the classes, in the order of [CharClasses.NAMES]. */
        private val COLUMNS =
            listOf(
                ITEM.TEXT_LETTERS_1,
                ITEM.TEXT_LETTERS_2,
                ITEM.TEXT_LETTERS_3,
                ITEM.TEXT_PUNCTUATION_1,
                ITEM.TEXT_PUNCTUATION_2,
                ITEM.TEXT_SPACES,
                ITEM.TEXT_BREAKS,
                ITEM.TEXT_OTHER,
            )

        private const val BATCH = 1000

        /** The rows read at a time as they are streamed. */
        private const val STREAMED = 10_000
    }
}
