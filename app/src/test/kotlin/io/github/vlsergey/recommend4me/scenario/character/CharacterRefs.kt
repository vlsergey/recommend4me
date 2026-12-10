package io.github.vlsergey.recommend4me.scenario.character

import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * THE CHARACTERS AS A SCENARIO NAMES THEM, turned into the application's numbers and back — a convention of writing
 * scenarios: "oc:female" and "oc:male" the original ones, "<catalogue>:<entry>" the character of that entry of a
 * catalogue ("fake:C1", "wikidata:Q79037"), any other a name the user gave one typing it; a pairing "pair:<a>|<b>" of
 * two of them, whatever their order.
 */
private val ORIGINALS = mapOf("oc:female" to UniverseFacet.ORIGINAL_FEMALE, "oc:male" to UniverseFacet.ORIGINAL_MALE)

private const val PAIR = "pair:"

private fun Stores.characters(): CharacterEntries = sources.first().characters

/** The number of the character a scenario names [ref]; failing of one the application has not. */
fun Stores.characterOf(ref: String): Long {
    ORIGINALS[ref]?.let {
        return it
    }
    val catalogue = ref.substringBefore(':', "")
    val entry = ref.substringAfter(':')
    val bound = if (catalogue.isEmpty()) null else characters().of(catalogue, listOf(entry))[entry]
    return bound ?: sources.first().characterNames.namedByUser(ref) ?: error("no character \"$ref\"")
}

/**
 * The key of a value of the [facet] a scenario names [ref]: of the characters and the pairings, the numbers of the
 * characters written out; of any other facet, [ref] as it is.
 */
fun Stores.characterKey(facet: String, ref: String): String =
    when {
        facet == UniverseFacets.PAIRINGS && ref.startsWith(PAIR) ->
            ref.removePrefix(PAIR).split('|').map(::characterOf).let { ValueKey.Pairing(it[0], it[1]).text }
        facet in UniverseFacet.CHARACTER_FACETS -> characterOf(ref).toString()
        else -> ref
    }

/**
 * The key of a character or a pairing a scenario names by its entry of a catalogue, its word of an original one or its
 * two ("pair:<a>|<b>"); null of a token that names none so — a name, a universe, a value of another field.
 */
fun Stores.characterValueOrNull(ref: String): String? = runCatching {
    when {
        ref.startsWith(PAIR) -> characterKey(UniverseFacets.PAIRINGS, ref)
        ':' in ref -> characterOf(ref).toString()
        else -> null
    }
}
    .getOrNull()

/**
 * A key of a value of the [facet] as a scenario names it ([characterKey] the other way round): a character by its entry
 * of a catalogue, an original one by its word, one of none by the name the user gave it; a pairing by its two, in the
 * order of their names. Of any other facet, the [key] as it is.
 */
fun Stores.characterRef(facet: String, key: String): String =
    when (facet) {
        UniverseFacets.PAIRINGS ->
            ValueKey.Pairing.read(key)?.pairing?.toList()?.let { two ->
                PAIR + two.map(::refOf).sortedBy { it.lowercase() }.joinToString("|")
            } ?: key
        in UniverseFacet.CHARACTER_FACETS -> key.toLongOrNull()?.let(::refOf) ?: key
        else -> key
    }

/** A character as a scenario names it, by its number. */
private fun Stores.refOf(character: Long): String {
    ORIGINALS.entries
        .firstOrNull { it.value == character }
        ?.let {
            return it.key
        }
    val entries = characters().entriesOf(listOf(character))[character].orEmpty()
    return entries.firstOrNull()?.value
        ?: sources.first().characterNames.localNames(listOf(character))[character]
        ?: "$character"
}
