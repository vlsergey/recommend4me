package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import org.jooq.DSLContext

/**
 * ONE CHARACTER IN TWO ENTRIES, AS A WORK'S CHARACTERS ARE READ (#158; owner, 2026-12-09): an entry merged into another
 * ([CharacterSameness]) is that other wherever a work's characters are read — an answer on it, a draft of it, a mark of
 * it, a pairing of it —, nothing moved: the user's word on the pair can part them again. Read by the keys asked alone,
 * of what the dictionary keeps of every entry (universe_character.main_id), never worked out here; an entry merged in
 * one universe is its main one in every other.
 */
class CharacterMains(private val db: DSLContext) {

    /**
     * Of the [values] of the [facet] — characters ("<catalogue>:<id>") of either facet of them, pairings of them — each
     * of an entry merged into another to the value it is: a character to its main one, a pairing to the pairing of the
     * main ones of its two (one of a character with its own other entry left as it is); of another facet none.
     */
    fun of(facet: String, values: Collection<String>): Map<String, String> =
        when (facet) {
            in UniverseFacet.CHARACTER_FACETS -> mainsOf(values)
            UniverseFacets.PAIRINGS -> pairingsOf(values)
            else -> emptyMap()
        }

    /** Of the pairings [values], those of a member merged into another entry to the pairing of the main ones. */
    private fun pairingsOf(values: Collection<String>): Map<String, String> {
        val members = values.mapNotNull { p -> UniverseFacet.members(p)?.let { p to it } }
        val mains = mainsOf(members.flatMap { it.second.toList() })
        if (mains.isEmpty()) return emptyMap()
        return members
            .mapNotNull { (p, ab) ->
                val a = mains[ab.first] ?: ab.first
                val b = mains[ab.second] ?: ab.second
                UniverseFacet.pairing(a, b).takeIf { a != b && it != p }?.let { p to it }
            }
            .toMap()
    }

    /** Of the characters [values], each of an entry merged into another to the value of that one. */
    private fun mainsOf(values: Collection<String>): Map<String, String> {
        val c = UNIVERSE_CHARACTER
        return byCatalogue(values)
            .flatMap { (catalogue, ids) ->
                ids.chunked(BATCH).flatMap { chunk ->
                    db.selectDistinct(c.CHARACTER_ID, c.MAIN_ID)
                        .from(c)
                        .where(WholeKeys.of(c.CATALOGUE, c.CHARACTER_ID, catalogue, chunk), c.MAIN_ID.isNotNull)
                        .fetch {
                            UniverseFacet.valueOf(catalogue, it.value1()!!) to
                                UniverseFacet.valueOf(catalogue, it.value2()!!)
                        }
                }
            }
            .toMap()
    }

    /**
     * Of the characters [values], every value of an entry merged into each: value to the values of its other entries;
     * none of a character nothing is merged into.
     */
    private fun mergedInto(values: Collection<String>): Map<String, Set<String>> {
        val c = UNIVERSE_CHARACTER
        val out = HashMap<String, MutableSet<String>>()
        byCatalogue(values).forEach { (catalogue, ids) ->
            ids.chunked(BATCH).forEach { chunk ->
                db.selectDistinct(c.MAIN_ID, c.CHARACTER_ID)
                    .from(c)
                    .where(WholeKeys.of(c.CATALOGUE, c.MAIN_ID, catalogue, chunk))
                    .fetch {
                        out.getOrPut(UniverseFacet.valueOf(catalogue, it.value1()!!)) { HashSet() } +=
                            UniverseFacet.valueOf(catalogue, it.value2()!!)
                    }
            }
        }
        return out
    }

    /**
     * Of the values of the [facet] [values] — characters, pairings — each to the values it stands for: itself and every
     * value of an entry merged into it — of a pairing, the pairings of either of its two's entries; of another facet,
     * none.
     */
    fun standingFor(facet: String, values: Collection<String>): Map<String, Set<String>> =
        when (facet) {
            in UniverseFacet.CHARACTER_FACETS ->
                mergedInto(values).let { merged -> values.associateWith { merged[it].orEmpty() + it } }
            UniverseFacets.PAIRINGS -> {
                val members = values.mapNotNull { p -> UniverseFacet.members(p)?.let { p to it } }
                val merged = mergedInto(members.flatMap { it.second.toList() })
                members.associate { (p, ab) ->
                    val firsts = merged[ab.first].orEmpty() + ab.first
                    val seconds = merged[ab.second].orEmpty() + ab.second
                    p to firsts.flatMap { a -> seconds.map { b -> UniverseFacet.pairing(a, b) } }.toSet()
                }
            }
            else -> emptyMap()
        }

    /** The ids of the [values] by catalogue; a value of no catalogue left out. */
    private fun byCatalogue(values: Collection<String>): Map<String, List<String>> =
        values
            .filter { !it.startsWith(PAIR) }
            .mapNotNull(UniverseFacet::parse)
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.distinct() }

    private companion object {
        /** The keys one query asks for: the length of its list, not a meaning. */
        const val BATCH = 1000

        /** The beginning of a pairing's value, no character's. */
        const val PAIR = "pair:"
    }
}
