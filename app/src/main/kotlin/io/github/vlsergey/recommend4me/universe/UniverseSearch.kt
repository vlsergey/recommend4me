package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.CHARACTER_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import org.jooq.DSLContext

/**
 * THE UNIVERSES AND THE CHARACTERS OF THE DICTIONARY FOUND BY A PIECE OF THEIR NAMES, any case: chosen in the database,
 * never every one read and named to find some.
 */
class UniverseSearch(private val db: DSLContext) {

    /**
     * The universes named holding [query]: the user's name, the one shown, the one worked out — and those bound to an
     * entry of the catalogue so named, in any language.
     */
    fun universesHolding(query: String): Set<Long> {
        val own =
            db.select(FANDOM.ID)
                .from(FANDOM)
                .where(
                    FANDOM.NAME.containsIgnoreCase(query)
                        .or(FANDOM.SHOWN_NAME.containsIgnoreCase(query))
                        .or(FANDOM.CALCULATED_NAME.containsIgnoreCase(query))
                )
                .fetchSet { it.value1()!! }
        val ofEntries =
            db.selectDistinct(FANDOM_ENTRY.FANDOM)
                .from(FANDOM_ENTRY)
                .join(UNIVERSE)
                .on(UNIVERSE.CATALOGUE.eq(FANDOM_ENTRY.CATALOGUE), UNIVERSE.UNIVERSE_ID.eq(FANDOM_ENTRY.ENTRY))
                .where(UNIVERSE.NAME.containsIgnoreCase(query).or(UNIVERSE.LABELS.containsIgnoreCase(query)))
                .fetchSet { it.value1()!! }
        return own + ofEntries
    }

    /**
     * The characters (the numbers of their normalized characters) named holding [query]: of the names, labels and
     * aliases of their entries in any language — two entries of one character are one (#158) —, and of the names the
     * user gave them.
     */
    fun charactersHolding(query: String): Set<String> {
        val c = UNIVERSE_CHARACTER
        val e = CHARACTER_ENTRY
        val n = NORMALIZED_CHARACTER
        val ofEntries =
            db.selectDistinct(e.NORMALIZED)
                .from(c)
                .join(e)
                .on(e.SOURCE.eq(c.CATALOGUE), e.ENTRY.eq(c.CHARACTER_ID))
                .where(
                    c.NAMES.containsIgnoreCase(query)
                        .or(c.LABELS.containsIgnoreCase(query))
                        .or(c.ALIASES.containsIgnoreCase(query))
                )
                .fetchSet { it.value1()!!.toString() }
        val named =
            db.select(n.ID).from(n).where(n.NAME.containsIgnoreCase(query)).fetchSet { it.value1()!!.toString() }
        return ofEntries + named
    }
}
