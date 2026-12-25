package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_AUTHOR
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_SERIES
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table

/**
 * THE TOPS OF THE WORDS OF THE NORMALIZED AUTHORS AND SERIES, a property of each (owner, 2026-12-01: "the tops of the
 * author and the series are kept in the database as properties of the normalized authors and series"): of every one the
 * sum of its works' tops ([WordTop], as packed), read and written by their ids; what the group's texts are made of
 * beside it ([TextCounts]), what a reader of every group's reads of it.
 */
class GroupTopRepository(private val db: DSLContext) {

    /** The table, its key, its top and what its texts are made of, of the groups of the [kind]. */
    private class Columns(
        val table: Table<*>,
        val id: Field<Long?>,
        val top: Field<ByteArray?>,
        val text: Field<ByteArray?>,
        val workWordsAt: Field<Instant?>,
    )

    private fun columnsOf(kind: MannerGroup) =
        when (kind) {
            MannerGroup.AUTHOR ->
                Columns(
                    NORMALIZED_AUTHOR,
                    NORMALIZED_AUTHOR.ID,
                    NORMALIZED_AUTHOR.WORD_TOP,
                    NORMALIZED_AUTHOR.TEXT_COUNTS,
                    NORMALIZED_AUTHOR.WORK_WORDS_AT,
                )
            MannerGroup.SERIES ->
                Columns(
                    NORMALIZED_SERIES,
                    NORMALIZED_SERIES.ID,
                    NORMALIZED_SERIES.WORD_TOP,
                    NORMALIZED_SERIES.TEXT_COUNTS,
                    NORMALIZED_SERIES.WORK_WORDS_AT,
                )
        }

    /** Record the date of the event. A delayed event must never overwrite a newer one. */
    fun wordsChanged(kind: MannerGroup, ids: Collection<Long>, at: Instant) {
        val c = columnsOf(kind)
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(c.table)
                .set(c.workWordsAt, at)
                .where(c.id.oneOf(chunk), c.workWordsAt.isNull.or(c.workWordsAt.lt(at)))
                .execute()
        }
    }

    /** The tops of the groups [ids] of the [kind] that have one: id to top. */
    fun of(kind: MannerGroup, ids: Collection<Long>): Map<Long, WordTop> {
        val c = columnsOf(kind)
        val out = HashMap<Long, WordTop>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(c.id, c.top).from(c.table).where(c.id.oneOf(chunk), c.top.isNotNull).fetch {
                out[it.value1()!!] = WordTop.unpack(it.value2()!!)
            }
        }
        return out
    }

    /** What the texts of the groups [ids] of the [kind] that have them are made of: id to it. */
    fun textOf(kind: MannerGroup, ids: Collection<Long>): Map<Long, TextCounts> {
        val c = columnsOf(kind)
        val out = HashMap<Long, TextCounts>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(c.id, c.text).from(c.table).where(c.id.oneOf(chunk), c.text.isNotNull).fetch {
                out[it.value1()!!] = TextCounts.unpack(it.value2()!!)
            }
        }
        return out
    }

    /**
     * What the texts of every group of the [kind] are made of, of those that have it, read whole by [reads]: id to it.
     */
    fun everyText(reads: WholeReads, kind: MannerGroup): Map<Long, TextCounts> {
        val c = columnsOf(kind)
        reads.check("what the texts of every ${kind.name.lowercase()} are made of")
        return db.select(c.id, c.text)
            .from(c.table)
            .where(c.text.isNotNull)
            .fetchMap(
                { it.value1()!! },
                { TextCounts.unpack(it.value2()!!) },
            )
    }

    /** The top of the group [id] of the [kind]; none: taken away. */
    fun save(kind: MannerGroup, id: Long, top: WordTop?) {
        val c = columnsOf(kind)
        db.update(c.table).set(c.top, top?.pack()).set(c.text, top?.text?.pack()).where(c.id.eq(id)).execute()
    }

    private companion object {
        /** The groups of one statement: the length of a query's list, not a meaning. */
        const val BATCH = 500
    }
}
