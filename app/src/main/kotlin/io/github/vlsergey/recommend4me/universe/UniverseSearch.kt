package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import org.jooq.DSLContext

/**
 * THE UNIVERSES AND THE CHARACTERS OF THE DICTIONARY FOUND BY A PIECE OF THEIR NAMES, any case: chosen in the database,
 * never every one read and named to find some.
 */
class UniverseSearch(private val db: DSLContext) {

    /** The universes named holding [query]: the user's name, the one shown, the one worked out. */
    fun universesHolding(query: String): Set<Long> =
        db.select(FANDOM.ID)
            .from(FANDOM)
            .where(
                FANDOM.NAME.containsIgnoreCase(query)
                    .or(FANDOM.SHOWN_NAME.containsIgnoreCase(query))
                    .or(FANDOM.CALCULATED_NAME.containsIgnoreCase(query))
            )
            .fetchSet { it.value1()!! }

    /**
     * The characters ("<catalogue>:<id>") named holding [query]: of their names, labels and aliases in any language.
     */
    fun charactersHolding(query: String): Set<String> {
        val c = UNIVERSE_CHARACTER
        return db.selectDistinct(c.CATALOGUE, c.CHARACTER_ID)
            .from(c)
            .where(
                c.NAMES.containsIgnoreCase(query)
                    .or(c.LABELS.containsIgnoreCase(query))
                    .or(c.ALIASES.containsIgnoreCase(query))
            )
            .fetchSet { UniverseFacet.valueOf(it.value1()!!, it.value2()!!) }
    }
}
