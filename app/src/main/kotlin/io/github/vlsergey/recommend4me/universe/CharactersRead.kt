package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.NamedCharacter
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeReads

/**
 * THE ENTRIES OF THE DICTIONARY'S UNIVERSES AS ONE OPERATION READS THEM: every universe's read at its first need and
 * once, with the names the user gave its entries — handed to every part of the operation that wants them, of which it
 * lives no longer. A pass of the chain of the facets read a universe's characters for the main characters, again for
 * the secondary ones, again for the pairings, and the names the user gave again for every universe; a reading of every
 * universe with its counts and then of their characters read every universe twice.
 *
 * MANY UNIVERSES READ AT ONCE ([read], [every]): every table of the dictionary once for them all — a universe at a time
 * was seven queries a universe, a reading of the chances every universe so.
 */
class CharactersRead(private val universes: UniverseRepository) {

    /** The universes read so far; guarded by itself. */
    private val read = HashMap<UniverseKey, List<KeptEntry>>()

    /** The characters of the normalized universes read so far ([castOf]); guarded by itself. */
    private val cast = HashMap<Long, List<NamedCharacter>>()

    /** Whether every universe of the dictionary is read: one not among them has no entry. */
    private var whole = false

    /** Every entry of the [universe], kept or not ([UniverseEntries.of]). */
    fun entries(universe: UniverseKey): List<KeptEntry> =
        synchronized(read) {
            read[universe]
                ?: if (whole) emptyList()
                else universes.entries.of(universe.catalogue, universe.id).also { read[universe] = it }
        }

    /**
     * The entries of the [universe] kept as characters, each of its normalized character ([KeptEntry.value]), an entry
     * merged into another not among them: that one has its names ([CharacterSameness]).
     */
    fun of(universe: UniverseKey): List<KeptEntry> = entries(universe).filter { it.shown && it.number != null }

    /** The [wanted] universes not read yet read at once, before they are asked for one by one. */
    fun read(wanted: Collection<UniverseKey>) =
        synchronized(read) {
            if (whole) return@synchronized
            val missing = wanted.filter { it !in read }.distinct()
            if (missing.isEmpty()) return@synchronized
            val found = universes.entries.ofUniverses(Which.of(missing))
            missing.forEach { read[it] = found[it].orEmpty() }
        }

    /**
     * Of each of the normalized [universes], its characters not ignored with every name each goes by
     * ([CharacterUniverses]): what the models read of the characters, of nothing of the catalogues. Every universe read
     * at its first need and once for the operation (owner, 2026-12-14: "caching for the run of one background task is
     * ok; cache per universe").
     */
    fun castOf(universes: Collection<Long>): Map<Long, List<NamedCharacter>> =
        synchronized(cast) {
            val missing = universes.filter { it !in cast }.distinct()
            if (missing.isNotEmpty()) {
                val found = this.universes.characters.charactersOf(missing)
                missing.forEach { cast[it] = found[it].orEmpty() }
            }
            universes.associateWith { cast.getValue(it) }
        }

    /** The names of the characters [numbers] that have any, read by their keys. */
    fun namesOf(numbers: Collection<Long>): Map<Long, List<String>> = universes.characters.namesOf(numbers)

    /**
     * The sex the catalogue says of every one of the characters [values] (their numbers) that it says one of, of the
     * original characters their own: read by their keys, whichever universe has them, none read whole.
     */
    fun sexesOf(values: Collection<String>): Map<String, CharacterSex> {
        val wanted = values.filter { it !in UniverseFacet.ORIGINAL_SEXES }.distinct()
        val read =
            if (wanted.isEmpty()) emptyMap()
            else universes.names.characterNames(wanted).mapNotNull { (v, n) -> n.second?.let { v to it } }.toMap()
        return read + UniverseFacet.ORIGINAL_SEXES.filterKeys { it in values }
    }

    /** Every universe of the dictionary read at once. */
    fun every(reads: WholeReads) =
        synchronized(read) {
            if (whole) return@synchronized
            universes.entries.ofUniverses(Which.every(reads)).forEach { (key, entries) ->
                read.putIfAbsent(key, entries)
            }
            whole = true
        }
}
