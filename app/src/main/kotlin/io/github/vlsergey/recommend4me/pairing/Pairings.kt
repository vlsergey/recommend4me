package io.github.vlsergey.recommend4me.pairing

import io.github.vlsergey.recommend4me.api.model.Pairing
import io.github.vlsergey.recommend4me.api.model.PairingCharacter
import io.github.vlsergey.recommend4me.character.CharacterMains
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

/**
 * THE PAIRINGS KNOWN, none kept of their own: every pairing the models of the sources of the types with universes know,
 * with the weight the model gives it over the works as a whole ([FacetSuggestions.weights]), and every pairing a work
 * was answered on or has in the index of the list — drafted from the site's tags among them — of each, its characters,
 * their universes, and the user's words on the works by it. A new pairing is but its key: marked on, it is known. The
 * works are marked by a pairing on its screen through the confirming of the marking
 * ([Marking][io.github.vlsergey.recommend4me.marking.Marking]).
 */
@Service
class Pairings(
    private val stores: Stores,
    private val suggestions: FacetSuggestions,
    private val indexes: ListIndexes,
) {

    /** The types with universes; the dictionary of universes is every type's, read through the first. */
    private fun types(): List<TypeStore> = stores.types.filter { it.type.universes }

    /** What is said of the pairings by the user and the models of every source: what [list] and [one] read. */
    private class Known {
        val yes = HashMap<String, Int>()
        val no = HashMap<String, Int>()
        val unknown = HashMap<String, Int>()
        /** The pairings the works have in the index of the list: drafted, answered, or the models' kept. */
        val listed = HashSet<String>()

        /** The weight of a pairing: the largest any source's model gives it. */
        val weights = HashMap<String, Double>()

        /**
         * The pairings of the models and of the index of the list read as the work's card reads them: one of a
         * character merged into another as the pairing of its main one, the largest weight standing; one of a character
         * with its own main one none ([CharacterMains]). The answers are read so already.
         */
        fun readAsMains(merging: CharacterMerging) {
            val mains = CharacterMains.of(merging, (weights.keys + listed).mapNotNull(ValueKey.Pairing::read))
            if (mains.none) return
            fun main(key: String) = ValueKey.Pairing.read(key)?.let { mains.key(it)?.text }
            val weighed = weights.toMap()
            weights.clear()
            weighed.forEach { (key, w) -> main(key)?.let { weights[it] = maxOf(weights[it] ?: w, w) } }
            val keys = listed.mapNotNull(::main)
            listed.clear()
            listed += keys
        }
    }

    /**
     * What is said of the pairings: of every one of them for the list — the pairings the works have in the index of the
     * list among them —, or of the pairing [one] alone, by its key, for its screen.
     */
    private fun known(types: List<TypeStore>, one: String? = null): Known {
        val out = Known()
        if (one == null)
            types.forEach { t ->
                out.listed += indexes.of(t.id).searching { ListFacetValues.valuesOf(it, UniverseFacets.PAIRINGS) }
            }
        types
            .flatMap { it.sources }
            .forEach { s ->
                // The answers on the pairings alone, by the index of the values; of one pairing, by its key
                val answers =
                    if (one == null) s.corrections.onValues.ofFacet(UniverseFacets.PAIRINGS)
                    else
                        s.corrections.onValues.facetsWith(
                            UniverseFacets.PAIRINGS,
                            listOfNotNull(ValueKey.Pairing.read(one)),
                        )
                answers.forEach { c -> (if (c.added) out.yes else out.no).merge(c.key.text, 1, Int::plus) }
                val unknown =
                    if (one == null) s.unknowns.ofFacet(UniverseFacets.PAIRINGS)
                    else s.unknowns.ofValue(UniverseFacets.PAIRINGS, one)
                unknown.forEach { out.unknown.merge(it.key, 1, Int::plus) }
                suggestions.weights(s, UniverseFacets.PAIRINGS)?.forEach { (key, w) ->
                    out.weights.merge(key, w, ::maxOf)
                }
            }
        types.firstOrNull()?.sources?.firstOrNull()?.let { out.readAsMains(it.characterMerging) }
        return out
    }

    fun list(): List<Pairing> {
        val types = types()
        val dictionary = types.firstOrNull() ?: return emptyList()
        val known = known(types)
        val keys =
            (known.weights.keys + known.yes.keys + known.no.keys + known.unknown.keys + known.listed).filter {
                UniverseFacet.members(it) != null
            }
        return described(dictionary, keys, known).sortedBy { it.name.lowercase() }
    }

    /** One pairing as listed, known or not — a new one is its key alone. A key of no two characters is refused. */
    fun one(key: String): Pairing {
        val types = types()
        val dictionary =
            types.firstOrNull() ?: throw Refusal.NO_UNIVERSES.refuse(HttpStatus.BAD_REQUEST, "No type has universes")
        if (UniverseFacet.members(key) == null)
            throw Refusal.NO_VALUE.refuse(HttpStatus.BAD_REQUEST, "'$key' is no pairing of two characters")
        // A pairing of a character merged into another shown as the pairing of its main one, as the card shows it
        val asked = ValueKey.Pairing.read(key)
        val merging = dictionary.sources.firstOrNull()?.characterMerging
        val main = asked?.let { p -> merging?.let { CharacterMains.of(it, listOf(p)).key(p) } }?.text ?: key
        return described(dictionary, listOf(main), known(types, one = main)).single()
    }

    /** The pairings [keys] named, with their characters and universes, and what is [known] of them. */
    private fun described(dictionary: TypeStore, keys: List<String>, known: Known): List<Pairing> {
        if (keys.isEmpty()) return emptyList()
        val members = keys.associateWith { UniverseFacet.members(it)!! }
        val characters = members.values.flatMap { it.toList() }.distinct()
        val named = dictionary.universes.names.characterNames(characters)
        // The universes of each character by its number, named by theirs
        val universesOf =
            dictionary.sources
                .firstOrNull()
                ?.draftDictionary
                ?.universesOfCharacters(characters.map(String::toLong))
                .orEmpty()
                .mapKeys { it.key.toString() }
                .mapValues { (_, of) -> of.map(FandomRepository::value) }
        val universeNames = dictionary.universes.shown.of(characters.flatMap { universesOf[it].orEmpty() }.distinct())
        val names = dictionary.sources.firstOrNull()?.names(UniverseFacets.PAIRINGS, keys).orEmpty()
        return keys.map { key ->
            val (a, b) = members.getValue(key)
            // A character the dictionary has not — a name the user typed, one of a universe removed since — by what is
            // known of it
            val ofPair =
                listOf(a, b).map { c ->
                    PairingCharacter(
                        c.toLong(),
                        named[c]?.first ?: UniverseFacet.ORIGINAL_CHARACTERS[c] ?: c,
                        UniverseFacet.originalCharacterKey(ValueKey.Character(c.toLong())),
                    )
                }
            Pairing(
                key = key,
                name = names[key]?.takeIf { it != key } ?: ofPair.joinToString(" / ") { it.name },
                characters = ofPair,
                universes =
                    listOf(a, b).flatMap { universesOf[it].orEmpty() }.distinct().mapNotNull { universeNames[it] },
                yes = known.yes[key] ?: 0,
                no = known.no[key] ?: 0,
                unknown = known.unknown[key] ?: 0,
                weight = known.weights[key],
            )
        }
    }
}
