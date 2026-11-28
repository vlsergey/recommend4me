package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE PAGES OF THE CHARACTERS IN THEIR CATALOGUES, of the characters asked for alone, by the index of the characters.
 */
class CharacterPages(private val db: DSLContext) {

    /** The page of every one of the characters [values] ("<catalogue>:<id>") the dictionary keeps: value to address. */
    fun of(values: Collection<String>): Map<String, String> =
        values
            .distinct()
            .mapNotNull { v ->
                v.substringBefore(':', "").takeIf { it.isNotEmpty() }?.let { it to v.substringAfter(':') }
            }
            .chunked(BATCH)
            .flatMap { chunk ->
                val c = UNIVERSE_CHARACTER
                db.select(c.CATALOGUE, c.CHARACTER_ID, c.URL)
                    .from(c)
                    .where(
                        chunk
                            .map { (catalogue, id) -> c.CATALOGUE.eq(catalogue).and(c.CHARACTER_ID.eq(id)) }
                            .fold(DSL.falseCondition(), Condition::or)
                    )
                    .fetch { UniverseFacet.valueOf(it.value1()!!, it.value2()!!) to it.value3()!! }
            }
            .toMap()

    private companion object {
        /** The characters asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 500
    }
}
