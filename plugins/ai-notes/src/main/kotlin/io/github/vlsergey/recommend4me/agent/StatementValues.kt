package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT
import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT_VALUE
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE VALUES THE STATEMENTS WERE FOUND SAYING OR RULING OUT, in the agents' database ([db]), moved as the dictionaries
 * merge them — what a foreign key across the files would do: a tag merged into another, a normalized character merged
 * into another, and the pairings of it with it.
 */
class StatementValues(private val db: DSLContext) {
    /**
     * The normalized character [from] merged into [into]: the statements of the characters found saying it, and of the
     * pairings found saying a pairing of it, say [into] and its pairing.
     */
    fun characterMerged(from: Long, into: Long) {
        CHARACTER_FIELDS.forEach { valueMerged(it, from.toString(), into.toString()) }
        val t = WORK_STATEMENT_VALUE
        val ofField = DSL.select(WORK_STATEMENT.ID).from(WORK_STATEMENT).where(WORK_STATEMENT.FACET.eq(PAIRINGS))
        db.selectDistinct(t.VALUE)
            .from(t)
            .where(t.STATEMENT.`in`(ofField), t.VALUE.startsWith("$from|").or(t.VALUE.endsWith("|$from")))
            .fetch { it.value1()!! }
            .forEach { pairing ->
                val two = pairing.split('|').map { if (it == from.toString()) into else it.toLong() }.sorted()
                valueMerged(PAIRINGS, pairing, "${two[0]}|${two[1]}")
            }
    }

    /**
     * The statements of the field [facet] found said or ruled out by its value [from], merged into [into], said or
     * ruled out by [into]: once of each, as [into] was found.
     */
    fun valueMerged(facet: String, from: String, into: String) = db.transaction { c ->
        val tx = DSL.using(c)
        val t = WORK_STATEMENT_VALUE
        val other = WORK_STATEMENT_VALUE.`as`("other")
        val ofField = DSL.select(WORK_STATEMENT.ID).from(WORK_STATEMENT).where(WORK_STATEMENT.FACET.eq(facet))
        val both = DSL.select(other.STATEMENT).from(other).where(other.VALUE.eq(into))
        tx.deleteFrom(t).where(t.VALUE.eq(from), t.STATEMENT.`in`(both), t.STATEMENT.`in`(ofField)).execute()
        tx.update(t).set(t.VALUE, into).where(t.VALUE.eq(from), t.STATEMENT.`in`(ofField)).execute()
    }
}

/** The fields of the main and of the secondary characters, their values the numbers of the normalized characters. */
private val CHARACTER_FIELDS = listOf(UniverseFacets.CHARACTERS, UniverseFacets.SECONDARY_CHARACTERS)

/** The field of the pairings, its values "<character>|<character>", the lesser number first. */
private const val PAIRINGS = UniverseFacets.PAIRINGS
