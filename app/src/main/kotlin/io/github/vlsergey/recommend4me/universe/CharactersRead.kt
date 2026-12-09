package io.github.vlsergey.recommend4me.universe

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
     * The entries of the [universe] kept as characters, an entry merged into another not among them: that one has its
     * names ([CharacterSameness]).
     */
    fun of(universe: UniverseKey): List<UniverseCharacter> = entries(universe).filter { it.shown }.map { it.character }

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
     * Of the universes read so far, the characters [values] ("<catalogue>:<id>") kept among them: what the values a
     * work may have are told by, of its universes read already — no universe read again, none read whole.
     */
    fun ofValues(values: Set<String>): Map<String, UniverseCharacter> =
        synchronized(read) {
            val out = HashMap<String, UniverseCharacter>()
            read.forEach { (u, entries) ->
                entries.forEach { e ->
                    val value = UniverseFacet.valueOf(u.catalogue, e.character.id)
                    if (e.shown && value in values) out[value] = e.character
                }
            }
            out
        }

    /**
     * The sex the catalogue says of every one of the characters [values] ("<catalogue>:<id>") that it says one of, of
     * the original characters their own: read by their keys, whichever universe has them, none read whole.
     */
    fun sexesOf(values: Collection<String>): Map<String, CharacterSex> {
        val wanted = values.filter { it !in UniverseFacet.ORIGINAL_SEXES }.distinct()
        val read =
            if (wanted.isEmpty()) emptyMap()
            else
                universes.names
                    .characterNames(Which.of(wanted))
                    .mapNotNull { (v, n) -> n.second?.let { v to it } }
                    .toMap()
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
