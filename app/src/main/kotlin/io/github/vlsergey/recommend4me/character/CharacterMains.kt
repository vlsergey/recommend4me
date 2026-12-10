package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.value.ValueKey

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

    companion object {
        /** The characters the [keys] are of — characters, pairings, any other value naming none — read by [merging]. */
        fun of(merging: CharacterMerging, keys: Collection<ValueKey>): CharacterMains {
            val characters = keys.flatMap { k -> listOfNotNull(k.character) + k.pairing?.toList().orEmpty() }
            return if (characters.isEmpty()) CharacterMains(emptyMap()) else CharacterMains(merging.mainsOf(characters))
        }
    }
}
