package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_AUTHOR
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_SERIES
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table

/**
 * THE TOPS OF THE WORDS OF THE NORMALIZED AUTHORS AND SERIES, a property of each (owner, 2026-12-01: "the tops of the
 * author and the series are kept in the database as properties of the normalized authors and series"): of every one the
 * sum of its works' tops ([WordTop], as packed) and the hash of what it was summed of, read and written by their ids;
 * the lengths of the words of the top beside it ([WordLengths]), what a reader of every group's reads of it.
 */
class GroupTopRepository(private val db: DSLContext) {

    /** The table, its key, its top and what it was made of, of the groups of the [kind]. */
    private class Columns(
        val table: Table<*>,
        val id: Field<Long?>,
        val top: Field<ByteArray?>,
        val made: Field<String?>,
        val lengths: Field<ByteArray?>,
    )

    private fun columnsOf(kind: MannerGroup) =
        when (kind) {
            MannerGroup.AUTHOR ->
                Columns(
                    NORMALIZED_AUTHOR,
                    NORMALIZED_AUTHOR.ID,
                    NORMALIZED_AUTHOR.WORD_TOP,
                    NORMALIZED_AUTHOR.WORD_TOP_MADE,
                    NORMALIZED_AUTHOR.WORD_LENGTHS,
                )
            MannerGroup.SERIES ->
                Columns(
                    NORMALIZED_SERIES,
                    NORMALIZED_SERIES.ID,
                    NORMALIZED_SERIES.WORD_TOP,
                    NORMALIZED_SERIES.WORD_TOP_MADE,
                    NORMALIZED_SERIES.WORD_LENGTHS,
                )
        }

    /** What the tops of the groups [ids] of the [kind] that have one were made of: id to it. */
    fun madeOf(kind: MannerGroup, ids: Collection<Long>): Map<Long, String> {
        val c = columnsOf(kind)
        val out = HashMap<Long, String>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(c.id, c.made).from(c.table).where(c.id.`in`(chunk), c.made.isNotNull).fetch {
                out[it.value1()!!] = it.value2()!!
            }
        }
        return out
    }

    /** The tops of the groups [ids] of the [kind] that have one: id to top. */
    fun of(kind: MannerGroup, ids: Collection<Long>): Map<Long, WordTop> {
        val c = columnsOf(kind)
        val out = HashMap<Long, WordTop>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(c.id, c.top).from(c.table).where(c.id.`in`(chunk), c.top.isNotNull).fetch {
                out[it.value1()!!] = WordTop.unpack(it.value2()!!)
            }
        }
        return out
    }

    /** The lengths of the words of the groups [ids] of the [kind] that have them: id to them. */
    fun lengthsOf(kind: MannerGroup, ids: Collection<Long>): Map<Long, WordLengths> {
        val c = columnsOf(kind)
        val out = HashMap<Long, WordLengths>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(c.id, c.lengths).from(c.table).where(c.id.`in`(chunk), c.lengths.isNotNull).fetch {
                out[it.value1()!!] = WordLengths.unpack(it.value2()!!)
            }
        }
        return out
    }

    /** The lengths of the words of every group of the [kind] that has them, read whole by what [reads]: id to them. */
    fun everyLengths(reads: WholeReads, kind: MannerGroup): Map<Long, WordLengths> {
        val c = columnsOf(kind)
        reads.check("the lengths of the words of every ${kind.name.lowercase()}")
        return db.select(c.id, c.lengths)
            .from(c.table)
            .where(c.lengths.isNotNull)
            .fetchMap(
                { it.value1()!! },
                { WordLengths.unpack(it.value2()!!) },
            )
    }

    /** The top of the group [id] of the [kind], made of what [made] tells; none of both: taken away. */
    fun save(kind: MannerGroup, id: Long, made: String?, top: WordTop?) {
        val c = columnsOf(kind)
        db.update(c.table)
            .set(c.top, top?.pack())
            .set(c.made, made)
            .set(c.lengths, top?.lengths?.pack())
            .where(c.id.eq(id))
            .execute()
    }

    /** The tops of the groups [ids] of the [kind] taken away: of no work with a top now. */
    fun remove(kind: MannerGroup, ids: Collection<Long>) {
        val c = columnsOf(kind)
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(c.table)
                .set(c.top, null as ByteArray?)
                .set(c.made, null as String?)
                .set(c.lengths, null as ByteArray?)
                .where(c.id.`in`(chunk))
                .execute()
        }
    }

    private companion object {
        /** The groups of one statement: the length of a query's list, not a meaning. */
        const val BATCH = 500
    }
}
