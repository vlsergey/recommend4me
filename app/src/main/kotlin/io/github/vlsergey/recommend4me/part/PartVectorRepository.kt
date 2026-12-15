package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.PART
import io.github.vlsergey.recommend4me.text.TextForm
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.Record
import org.jooq.impl.DSL

/** A part whose text is to be encoded: its text and the hash it will be kept with. */
class PartToEncode(val itemId: Long, val partId: String, val content: String, val hash: String)

/**
 * A part of a work due to be encoded: its text of the [hash], and what of it waits — its [windows], its [pieces], its
 * [fullText] vectors, several, or none: a part due by a date its encoding is required after, whose vectors are as they
 * are to be, is only dated encoded.
 */
class PartWaiting(
    val itemId: Long,
    val partId: String,
    val hash: String,
    val windows: Boolean,
    val pieces: Boolean,
    val fullText: Boolean,
) {
    /** Whether anything of the part waits. */
    val waits: Boolean
        get() = windows || pieces || fullText
}

/**
 * What the vectors of the parts of the type are encoded by now: the windows by an encoder whose windows are of every
 * part encoded since [windowsSince], their pieces by the projection [pieces] and their full-text vectors by the centre
 * [fullText] when there are any; every part encoded before [required] encoded again.
 */
class PartEncoding(val windowsSince: Instant, val pieces: String?, val fullText: String?, val required: Instant)

/**
 * The vector of every window of every part of one source's works: a long text is a set of vectors rather than their
 * average. The vectors are kept in the [store], outside the database; the database says how many ([PART.WINDOWS]) and
 * when they were written of the part's text ([PART.ENCODED_AT]).
 */
class PartVectorRepository(private val db: DSLContext, private val store: PartStore) {

    /**
     * The next [n] parts due to be encoded by the [encoding]: those waiting since their texts changed — kept, on the
     * site, encoded never or before — the one waiting longest first ([PART.ENCODING_WAITS]), then those encoded before
     * the date the encoding of now is [PartEncoding.required] after, the one encoded longest ago first: both found by
     * their indexes, no part walked to find them (owner, 2026-12-15: "the encoding of the chapters taken by the times,
     * as every other work").
     */
    fun due(n: Int, encoding: PartEncoding): List<PartWaiting> {
        val changed =
            db.select(FIELDS)
                .from(PART)
                .where(PART.ENCODING_WAITS.gt(Instant.EPOCH))
                .orderBy(PART.ENCODING_WAITS)
                .limit(n)
                .fetch()
        val keys = changed.map { it[PART.ITEM_ID] to it[PART.PART_ID] }.toSet()
        val older =
            if (changed.size >= n) emptyList()
            else
                db.select(FIELDS)
                    .from(PART)
                    .where(PART.ENCODED_AT.lt(encoding.required), PART.CONTENT_HASH.isNotNull, onSite)
                    .orderBy(PART.ENCODED_AT)
                    .limit(n - changed.size)
                    .fetch()
                    .filter { (it[PART.ITEM_ID] to it[PART.PART_ID]) !in keys }
        return (changed + older).map { waitingOf(it, encoding) }
    }

    /** Whether some part of the source waits to be encoded since its text changed. */
    fun anyWaiting(): Boolean = db.fetchExists(PART, PART.ENCODING_WAITS.gt(Instant.EPOCH))

    /** What of the part of the row [r] waits to be encoded by the [encoding]. */
    private fun waitingOf(r: Record, encoding: PartEncoding): PartWaiting {
        val encoded = r[PART.ENCODED_AT]
        return PartWaiting(
            r[PART.ITEM_ID]!!,
            r[PART.PART_ID]!!,
            r[PART.CONTENT_HASH]!!,
            windows =
                encoded == null ||
                    encoded < r[PART.TEXT_CHANGED_AT]!! ||
                    encoded < encoding.windowsSince ||
                    r[PART.WINDOWS] == null,
            pieces = encoding.pieces != null && r[PART.PIECES] != encoding.pieces,
            fullText = encoding.fullText != null && r[PART.FULL_TEXT] != encoding.fullText,
        )
    }

    /** The vectors of the windows kept of the [parts] — item and part —, by part; a part of none left out. */
    fun windowsOfParts(parts: List<Pair<Long, String>>): Map<Pair<Long, String>, List<FloatArray>> =
        parts
            .groupBy({ it.first }, { it.second })
            .flatMap { (item, own) -> store.windows(item.toString(), own).map { (part, w) -> (item to part) to w } }
            .toMap()

    /** The texts of the [parts] in the [form] asked, of the store; a part whose text the store lost left out. */
    fun texts(parts: List<PartWaiting>, form: TextForm): List<PartToEncode> = parts.mapNotNull { p ->
        store.text(p.itemId.toString(), p.partId, form)?.let { PartToEncode(p.itemId, p.partId, it, p.hash) }
    }

    /**
     * Replaces the vectors of the windows of a part, made of its text of the [hash]: kept, then told — of a part whose
     * text changed meanwhile, kept and not told: its text of now waits to be encoded.
     */
    fun saveVectors(itemId: Long, partId: String, hash: String, windows: List<FloatArray>) {
        store.putWindows(itemId.toString(), partId, windows)
        db.update(PART)
            .set(PART.WINDOWS, windows.size)
            .where(PART.ITEM_ID.eq(itemId), PART.PART_ID.eq(partId), PART.CONTENT_HASH.eq(hash))
            .execute()
    }

    /**
     * The [parts] — item, part and the hash of the text they were encoded of — encoded of their texts read [at], their
     * vectors all written: dated so, what waited of them done; a part whose text changed since, not.
     */
    fun encoded(parts: Collection<Triple<Long, String, String>>, at: Instant) = parts.forEach { (item, part, hash) ->
        db.update(PART)
            .set(PART.ENCODED_AT, at)
            .where(PART.ITEM_ID.eq(item), PART.PART_ID.eq(part), PART.CONTENT_HASH.eq(hash))
            .execute()
    }

    /** How many window vectors the source's items have in all: counted by the database, no row read. */
    fun windowTotal(): Long =
        db.select(DSL.sum(PART.WINDOWS)).from(PART).where(PART.WINDOWS.gt(0), onSite).fetchOne()?.value1()?.toLong()
            ?: 0L

    /** How many window vectors each of the items [ids] has, a batch a query. */
    fun windowCountsOf(ids: Collection<Long>): Map<Long, Int> {
        val out = HashMap<Long, Int>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(PART.ITEM_ID, DSL.sum(PART.WINDOWS))
                .from(PART)
                .where(PART.ITEM_ID.oneOf(chunk), PART.WINDOWS.gt(0), onSite)
                .groupBy(PART.ITEM_ID)
                .fetch { out[it.value1()!!] = it.value2()!!.toInt() }
        }
        return out
    }

    /**
     * The texts of [n] parts of the source drawn at random, in the [form] asked: what the projection of the pieces is
     * learnt of.
     */
    fun sampleTexts(n: Int, form: TextForm): List<String> =
        db.select(PART.ITEM_ID, PART.PART_ID)
            .from(PART)
            .where(PART.CONTENT_HASH.isNotNull, onSite)
            .orderBy(DSL.rand())
            .limit(n)
            .fetch()
            .mapNotNull { r -> store.text(r.value1()!!.toString(), r.value2()!!, form) }

    private companion object {
        /** The items read by one statement: the length of a query's list, not a meaning. */
        const val BATCH = 500

        /** What a part due is read with: what of it waits told of them. */
        val FIELDS =
            listOf(
                PART.ITEM_ID,
                PART.PART_ID,
                PART.CONTENT_HASH,
                PART.TEXT_CHANGED_AT,
                PART.ENCODED_AT,
                PART.WINDOWS,
                PART.PIECES,
                PART.FULL_TEXT,
            )
    }
}
