package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.value.ValueKey
import java.time.Instant

/**
 * THE VALUES OF THE WORKS' CHARACTERS AS THE MODELS, THE CARD AND THE LIST READ THEM ([CharacterMerging]): a character
 * merged into another read as that one, a pairing of it as the pairing of that one — a pairing of a character with one
 * merged into it no pairing at all, never one of a character with itself (an original character paired with itself, two
 * original women, stays). [of]: the characters merged among those read, each to its main one.
 */
class CharacterMains(private val of: Map<Long, Long>) {

    /** Whether no character read is merged into another: every value is read as it is. */
    val none: Boolean
        get() = of.isEmpty()

    /** The main character of the [character]: itself of one merged into none. */
    fun main(character: Long): Long = of[character] ?: character

    /**
     * The value [key] as the models read it: a character merged as its main one, a pairing of one as that of its main
     * one; null of a pairing whose two are one character so. A value of any other kind as it is.
     */
    fun key(key: ValueKey): ValueKey? {
        if (of.isEmpty()) return key
        val character = key.character
        val pairing = key.pairing
        return when {
            character != null -> of[character]?.let(ValueKey::Character) ?: key
            pairing != null -> {
                val a = main(pairing.first)
                val b = main(pairing.second)
                if (a == pairing.first && b == pairing.second) key else if (a == b) null else ValueKey.Pairing(a, b)
            }
            else -> key
        }
    }

    /**
     * The [rows] read as the values of their main characters ([valueOf]: what a row is the value of, [readAs]: the row
     * as the value given): of one [owner] — an item of a facet — said of more than one value read as one, the newest by
     * [at] standing; a row of a pairing read as none left out.
     */
    fun <T> newest(
        rows: List<T>,
        valueOf: (T) -> ValueKey,
        owner: (T) -> Any,
        at: (T) -> Instant,
        readAs: (T, ValueKey) -> T,
    ): List<T> =
        if (of.isEmpty()) rows
        else
            rows
                .mapNotNull { r -> valueOf(r).let { k -> key(k)?.let { if (it == k) r else readAs(r, it) } } }
                .groupBy { r -> owner(r) to valueOf(r) }
                .map { (_, same) -> same.maxBy(at) }

    /**
     * The values the answers read as the [values] — values of main characters ([key]) — are given on, the characters
     * merged into them read by [merging]: of a character, itself and the characters merged into it; of a pairing, every
     * pairing of its two or of those merged into either. Any other value as it is.
     */
    fun asked(merging: CharacterMerging, values: Collection<ValueKey>): Set<ValueKey> {
        val absorbed = merging.absorbedOf(values.flatMap(::charactersOf))
        fun with(c: Long) = listOf(c) + absorbed[c].orEmpty()
        return values.flatMapTo(HashSet()) { k ->
            val character = k.character
            val pairing = k.pairing
            when {
                character != null -> with(character).map(ValueKey::Character)
                pairing != null ->
                    with(pairing.first).flatMap { a -> with(pairing.second).map { b -> ValueKey.Pairing(a, b) } }
                else -> listOf(k)
            }
        }
    }

    companion object {
        /** The characters the [keys] are of — characters, pairings, any other value naming none — read by [merging]. */
        fun of(merging: CharacterMerging, keys: Collection<ValueKey>): CharacterMains {
            val characters = keys.flatMap(::charactersOf)
            return if (characters.isEmpty()) CharacterMains(emptyMap()) else CharacterMains(merging.mainsOf(characters))
        }

        private fun charactersOf(k: ValueKey): List<Long> = listOfNotNull(k.character) + k.pairing?.toList().orEmpty()
    }
}
