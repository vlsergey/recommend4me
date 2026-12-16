package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.PART
import io.github.vlsergey.recommend4me.text.TextForm
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A part whose text is to be encoded: its text and the hash it will be kept with. */
class PartToEncode(val itemId: Long, val partId: String, val content: String, val hash: String)

/**
 * A part of a work due to be encoded, its text of the [hash]: its windows and their full-text vectors made anew — its
 * text changed, or its windows of another encoder.
 */
class PartWaiting(val itemId: Long, val partId: String, val hash: String)

/**
 * The vector of every window of every part of one source's works: a long text is a set of vectors rather than their
 * average. The vectors are kept in the [store], outside the database; the database says how many ([PART.WINDOWS]) and
 * when they were written of the part's text ([PART.ENCODED_AT]).
 */
class PartVectorRepository(private val db: DSLContext, private val store: PartStore) {

    /**
     * The next [n] parts due to be encoded: those waiting since their texts changed — kept, on the site, encoded never
     * or before — the one waiting longest first ([PART.ENCODING_WAITS]), then those encoded before the date the windows
     * are [required] to be encoded after — of the encoder of now since then —, the one encoded longest ago first: both
     * found by their indexes, no part walked to find them (owner, 2026-12-15: "the encoding of the chapters taken by
     * the times, as every other work").
     */
    fun due(n: Int, required: Instant): List<PartWaiting> {
        val changed =
            db.select(DUE_FIELDS)
                .from(PART)
                .where(PART.ENCODING_WAITS.gt(Instant.EPOCH))
                .orderBy(PART.ENCODING_WAITS)
                .limit(n)
                .fetch()
        val keys = changed.map { it[PART.ITEM_ID] to it[PART.PART_ID] }.toSet()
        val older =
            if (changed.size >= n) emptyList()
            else
                db.select(DUE_FIELDS)
                    .from(PART)
                    .where(PART.ENCODED_AT.lt(required), PART.CONTENT_HASH.isNotNull, onSite)
                    .orderBy(PART.ENCODED_AT)
                    .limit(n - changed.size)
                    .fetch()
                    .filter { (it[PART.ITEM_ID] to it[PART.PART_ID]) !in keys }
        return (changed + older).map { PartWaiting(it[PART.ITEM_ID]!!, it[PART.PART_ID]!!, it[PART.CONTENT_HASH]!!) }
    }

    /** Whether some part of the source waits to be encoded since its text changed. */
    fun anyWaiting(): Boolean = db.fetchExists(PART, PART.ENCODING_WAITS.gt(Instant.EPOCH))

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

    private companion object {
        /** The items read by one statement: the length of a query's list, not a meaning. */
        const val BATCH = 500
    }
}

/** What a part due is read with. */
private val DUE_FIELDS = listOf(PART.ITEM_ID, PART.PART_ID, PART.CONTENT_HASH)
