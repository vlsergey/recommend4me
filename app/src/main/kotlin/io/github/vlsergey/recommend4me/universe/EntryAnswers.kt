package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_CHARACTER_MARK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_UNKNOWN
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL

/**
 * THE USER'S ANSWERS ON THE CHARACTERS OF AN ENTRY GOING ([EntryRemoval]) — ✓ and ✕ of either facet of the characters,
 * "?" alike — and on the pairings of any of them: counted by their works, and taken back. By the index of the facets'
 * values: a portion of the characters a query.
 */
internal object EntryAnswers {

    /** The works of the answers on the characters [going] of the [catalogue] and on their pairings: one an answer. */
    fun worksOf(db: DSLContext, catalogue: String, going: List<String>): List<Long> = TABLES.flatMap { table ->
        conditionsOf(table, catalogue, going).flatMap { on ->
            db.select(table.work).from(table.table).where(on).fetch { it.value1()!! }
        }
    }

    /** The answers on the characters [going] of the [catalogue] and on their pairings taken back; their works. */
    fun drop(t: DSLContext, catalogue: String, going: List<String>): Set<Long> =
        // The marks of the characters going first: they stand on the answers on them
        (listOf(MARKS) + TABLES).flatMapTo(HashSet()) { table ->
            conditionsOf(table, catalogue, going).flatMap { on ->
                t.select(table.work)
                    .from(table.table)
                    .where(on)
                    .fetch { it.value1()!! }
                    .also {
                        t.deleteFrom(table.table).where(on).execute()
                    }
            }
        }

    /** The conditions of the answers of the [table] on the characters [going] and on the pairings of any of them. */
    private fun conditionsOf(table: AnswerTable, catalogue: String, going: List<String>): List<Condition> =
        going
            .map { UniverseFacet.valueOf(catalogue, it) }
            .chunked(CHUNK)
            .flatMap { values ->
                val pairings = values.flatMap { v ->
                    listOf(table.value.startsWith("pair:$v|"), table.value.endsWith("|$v"))
                }
                UniverseFacet.CHARACTER_FACETS.map { WholeKeys.of(table.facet, table.value, it, values) } +
                    table.facet.eq(UniverseFacets.PAIRINGS).and(DSL.or(pairings))
            }

    /** A table of the user's answers on the values of the works' facets, by the columns read here. */
    private class AnswerTable(
        val table: Table<*>,
        val work: Field<Long?>,
        val facet: Field<String?>,
        val value: Field<String?>,
    )

    /** The answers ✓ and ✕, and the answers "?". */
    private val TABLES =
        listOf(
            WORK_FACET_CORRECTION.let { AnswerTable(it, it.WORK, it.FACET, it.VALUE_KEY) },
            WORK_FACET_UNKNOWN.let { AnswerTable(it, it.WORK, it.FACET, it.VALUE_KEY) },
        )

    /** The marks of the characters, kept beside the answers on them. */
    private val MARKS = WORK_CHARACTER_MARK.let { AnswerTable(it, it.WORK, it.FACET, it.VALUE_KEY) }

    /** The characters a query asks of at most. */
    private const val CHUNK = 200
}
