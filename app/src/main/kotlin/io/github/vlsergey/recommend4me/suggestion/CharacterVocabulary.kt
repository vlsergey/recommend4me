package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.universe.CharacterSex
import io.github.vlsergey.recommend4me.universe.CharactersRead
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import java.util.concurrent.ConcurrentHashMap

/**
 * THE DICTIONARY OF THE MAIN AND THE SECONDARY CHARACTERS: every character of every universe — by all its names: the
 * fans write the one they like — and the original characters; a work is given those of its own universes. Of the works
 * read, the characters of their universes alone: no other is chosen from ([FacetData.load]).
 */
internal object CharacterVocabulary {
    /**
     * The characters of the universes of the works read, as the models read them ([CharactersRead.castOf]): each
     * universe's characters by their values ([ofUniverse]), the names every one goes by ([names]).
     */
    private class Characters(val ofUniverse: Map<Long, Set<String>>, val names: Map<String, List<String>>)

    /**
     * The vocabulary of the [facet] of characters of the works [ids]: what scoring the works by the scoring kept needs
     * alone — the characters each may have, those it may not, their names looked for.
     */
    fun of(
        facet: String,
        ids: Collection<Long>,
        made: WorkChances,
        characters: CharactersRead,
        answers: Answers,
    ): Vocabulary {
        val universes = WorkUniverses.universesOf(answers, made)
        val dictionary = readOf(ids, universes, characters)
        val out = WorkUniverses.leftOut(answers, facet, made)
        val named = namedBy(universes, dictionary, out)
        val mayOf = mayHave(universes, dictionary.ofUniverse)
        val barred = { id: Long ->
            out(id).filterTo(HashSet()) { it in mayOf(id) && it !in UniverseFacet.ORIGINAL_CHARACTERS }
        }
        return Vocabulary(emptyMap(), allowed = mayOf, names = named, barred = barred)
    }

    /**
     * The value side of the characters [values] alone, read by their keys: their names ([CharactersRead.namesOf]) and
     * their sexes. Of a pass over every work, the characters its works were named with: no character of the dictionary
     * no work was named with is guessed, nor are the names a character goes by learnt from (owner, 2026-12-01: "remove
     * it of the characters too, it works rather badly by the results").
     */
    fun sideOf(characters: CharactersRead, values: Set<String>): Vocabulary {
        val names = characters.namesOf(values.mapNotNull { it.toLongOrNull() }).mapKeys { it.key.toString() }
        val sexes = characters.sexesOf(values)
        val shown =
            UniverseFacet.ORIGINAL_CHARACTERS.filterKeys { it in values } +
                names.mapValues { it.value.joinToString(" / ") }
        return Vocabulary(
            shown,
            allowed = null,
            // A work's tags tell the sex of its main characters
            groupings = { list ->
                listOf(
                    ValueGrouping(
                        "sex",
                        CharacterSex.entries.map { it.name },
                        list.map { c -> sexes[c]?.let { intArrayOf(it.ordinal) } ?: IntArray(0) },
                    )
                )
            },
        )
    }

    /** The characters of the universes of the works [ids], every universe read once for the operation. */
    private fun readOf(
        ids: Collection<Long>,
        universes: Map<Long, List<Long>>,
        characters: CharactersRead,
    ): Characters {
        val cast = characters.castOf(ids.flatMap { universes[it].orEmpty() }.toSet())
        val names = HashMap<String, List<String>>()
        cast.values.flatten().forEach { names[it.number.toString()] = it.names }
        return Characters(cast.mapValues { (_, own) -> own.mapTo(HashSet()) { it.number.toString() } }, names)
    }

    /**
     * The characters of a work's universes, looked for in its words: a work of none is not counted. One map of names
     * for every work of the same universes, made once for them all, the work's characters left out ([out]) told apart —
     * not a map of a universe's thousands of characters made and compared a work — the index reading the names once for
     * every work of the universes.
     */
    private fun namedBy(
        universes: Map<Long, List<Long>>,
        dictionary: Characters,
        out: (Long) -> Set<String>,
    ): (Long) -> Named? {
        val ofUniverses = HashMap<Set<Long>, Map<String, List<String>>>()
        val nameSets = HashMap<Pair<Set<Long>, Set<String>>, Named>()
        return { id: Long ->
            val us = universes[id].orEmpty().toSet()
            val own =
                ofUniverses.getOrPut(us) {
                    us.flatMap { dictionary.ofUniverse[it].orEmpty() }
                        .toSet()
                        .associateWith { dictionary.names[it].orEmpty() }
                }
            val left = out(id).filterTo(HashSet()) { it in own }
            if (left.size == own.size) null else nameSets.getOrPut(us to left) { Named(own, left) }
        }
    }

    /**
     * What a work may have: one set for every work of the same universes — of a large universe thousands of characters,
     * not a copy a work — its own characters of the other facet barred apart.
     */
    private fun mayHave(
        universes: Map<Long, List<Long>>,
        ofUniverse: Map<Long, Set<String>>,
    ): (Long) -> Set<String> {
        val unions = ConcurrentHashMap<Set<Long>, Set<String>>()
        return { id ->
            universes[id].orEmpty().toSet().let { us ->
                unions.computeIfAbsent(us) {
                    us.flatMap { ofUniverse[it].orEmpty() }.toSet() + UniverseFacet.ORIGINAL_CHARACTERS.keys
                }
            }
        }
    }
}
