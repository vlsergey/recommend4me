package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_CHARACTER_MARK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_UNKNOWN
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.TableField
import org.jooq.impl.DSL

/**
 * A change of what the normalized characters are to each other: [items] the items of the works it changes, by their
 * sources — whose answers on them are read otherwise now.
 */
sealed interface CharacterChange {
    val items: Map<String, List<Long>>
}

/**
 * The normalized character [from] merged into [into], the works' answers on it moved: the items of the works whose
 * answers moved, by their sources ([items]).
 */
class CharacterMerged(val from: Long, val into: Long, override val items: Map<String, List<Long>>) : CharacterChange

/**
 * The normalized [characters] merged into another ([CharacterMerging]) or parted from it, each keeping its answers,
 * read as its main one's while merged: the items of the works answered on them, by their sources ([items]).
 */
class CharacterRelated(val characters: List<Long>, override val items: Map<String, List<Long>>) : CharacterChange

/**
 * THE USER'S ANSWERS ON A CHARACTER MERGED INTO ANOTHER MADE ANSWERS ON THAT ONE (owner, 2026-12-10: a character is
 * one, whichever entries name it): of the main and the secondary characters the answers on it — ✓, ✕ and "?" —, of the
 * pairings those on a pairing of it, each moved to the value of [into]; of a work answered on both, the newest
 * standing, as a merge of two tags keeps them; the marks of a character going with its answer, gone with one said not
 * the work's. Written within the transaction [t] is of, by the index of the facets' values.
 */
internal object CharacterAnswersMerge {

    /** The answers on [from] made answers on [into]; the character merged told, with the items of the works moved. */
    fun merged(t: DSLContext, from: Long, into: Long): CharacterMerged {
        val works = HashSet<Long>()
        TABLES.forEach { table ->
            CHARACTER_FACETS.forEach { facet ->
                works += table.move(t, facet, listOf(from.toString()), mapOf(from.toString() to into.toString()))
            }
            val pairings =
                t.selectDistinct(table.value)
                    .from(table.table)
                    .where(
                        table.facet.eq(UniverseFacets.PAIRINGS),
                        table.value.startsWith("$from|").or(table.value.endsWith("|$from")),
                    )
                    .fetch { it.value1()!! }
            val moved = pairings.associateWith { p ->
                p.split('|')
                    .map { if (it == from.toString()) into else it.toLong() }
                    .let {
                        UniverseFacets.pairing(it[0], it[1])
                    }
            }
            works += table.move(t, UniverseFacets.PAIRINGS, pairings, moved)
        }
        return CharacterMerged(from, into, itemsOf(t, works))
    }

    /**
     * The [characters] merged into another or parted from the one they were merged into, told with the items of the
     * works answered on them ([answeredOn]): what reads their answers reads them anew.
     */
    fun related(t: DSLContext, characters: List<Long>): CharacterRelated =
        CharacterRelated(characters, itemsOf(t, answeredOn(t, characters)))

    /**
     * The normalized works answered on any of the [characters] — a ✓, a ✕ or a "?" of the main or the secondary
     * characters, or of a pairing of one —, by the index of the answers' values.
     */
    fun answeredOn(t: DSLContext, characters: List<Long>): Set<Long> {
        val works = HashSet<Long>()
        val keys = characters.map(Long::toString)
        TABLES.forEach { table ->
            CHARACTER_FACETS.forEach { facet ->
                works += table.worksOf(t, table.facet.eq(facet).and(table.value.oneOf(keys)))
            }
            keys.forEach { c ->
                works +=
                    table.worksOf(
                        t,
                        table.facet
                            .eq(UniverseFacets.PAIRINGS)
                            .and(table.value.startsWith("$c|").or(table.value.endsWith("|$c"))),
                    )
            }
        }
        return works
    }

    /** The items of the normalized [works], by their sources: by the index of the works. */
    private fun itemsOf(t: DSLContext, works: Set<Long>): Map<String, List<Long>> =
        works
            .chunked(BATCH)
            .flatMap { chunk ->
                t.select(SITE_WORK.SOURCE, SITE_WORK.ITEM)
                    .from(SITE_WORK)
                    .where(SITE_WORK.NORMALIZED.oneOf(chunk))
                    .fetch { it.value1()!! to it.value2()!! }
            }
            .groupBy({ it.first }, { it.second })

    /** A table of the user's answers on the works' values, its moment of the answer [said]; [marked]: of ✓ and ✕. */
    private class AnswerTable(
        val table: Table<*>,
        private val work: TableField<*, Long?>,
        val facet: TableField<*, String?>,
        val value: TableField<*, String?>,
        private val said: Field<*>,
        private val marked: Boolean,
    ) {
        /**
         * The answers on the [values] of the [facet] moved to the values [to] gives them: of a work answered on the new
         * value too, the newest standing. The works whose answers moved.
         */
        fun move(t: DSLContext, facet: String, values: Collection<String>, to: Map<String, String>): Set<Long> {
            if (values.isEmpty()) return emptySet()
            val rows =
                t.select(work, value, said)
                    .from(table)
                    .where(this.facet.eq(facet), value.oneOf(values + to.values))
                    .fetch()
            val moved = HashSet<Long>()
            rows
                .groupBy { it.value1()!! }
                .forEach { (w, own) ->
                    own.filter { it.value2() in values }
                        .forEach { r ->
                            val old = r.value2()!!
                            val new = to.getValue(old)
                            if (old == new) return@forEach
                            val there = own.firstOrNull { it.value2() == new }
                            val newer = there == null || compare(r.value3(), there.value3()) > 0
                            if (newer) {
                                if (there != null) drop(t, w, facet, new)
                                copy(t, w, facet, old, new)
                            }
                            drop(t, w, facet, old)
                            moved += w
                        }
                }
            return moved
        }

        /** The works whose answers [condition] chooses. */
        fun worksOf(t: DSLContext, condition: Condition): Set<Long> =
            t.selectDistinct(work).from(table).where(condition).fetchSet { it.value1()!! }

        @Suppress("UNCHECKED_CAST")
        private fun compare(a: Any?, b: Any?): Int = (a as Comparable<Any>).compareTo(b as Any)

        /** The answer of the [work] on [old] written anew on [new], the marks on it with it. */
        private fun copy(t: DSLContext, work: Long, facet: String, old: String, new: String) {
            val columns = table.fields().toList()
            val values = columns.map { f -> if (f == value) DSL.inline(new) else f }
            t.insertInto(table, columns)
                .select(t.select(values).from(table).where(this.work.eq(work), this.facet.eq(facet), value.eq(old)))
                .execute()
            if (marked) {
                val m = WORK_CHARACTER_MARK
                t.update(m)
                    .set(m.VALUE_KEY, new)
                    .where(m.WORK.eq(work), m.FACET.eq(facet), m.VALUE_KEY.eq(old))
                    .execute()
            }
        }

        /** The answer of the [work] on [value] gone, the marks on it first. */
        private fun drop(t: DSLContext, work: Long, facet: String, value: String) {
            if (marked) {
                val m = WORK_CHARACTER_MARK
                t.deleteFrom(m).where(m.WORK.eq(work), m.FACET.eq(facet), m.VALUE_KEY.eq(value)).execute()
            }
            t.deleteFrom(table).where(this.work.eq(work), this.facet.eq(facet), this.value.eq(value)).execute()
        }
    }

    /** The facets of the main and the secondary characters. */
    private val CHARACTER_FACETS = listOf(UniverseFacets.CHARACTERS, UniverseFacets.SECONDARY_CHARACTERS)

    /** The answers ✓ and ✕, with the marks on them, and the answers "?". */
    private val TABLES =
        listOf(
            WORK_FACET_CORRECTION.let {
                AnswerTable(it, it.WORK, it.FACET, it.VALUE_KEY, it.CORRECTED_AT, marked = true)
            },
            WORK_FACET_UNKNOWN.let { AnswerTable(it, it.WORK, it.FACET, it.VALUE_KEY, it.SAID_AT, marked = false) },
        )

    /** The keys a query asks for at most. */
    private const val BATCH = 1000
}
