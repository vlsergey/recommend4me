package io.github.vlsergey.recommend4me.universe

/**
 * THE UNIVERSES OF THE DICTIONARY AS A PLUGIN READS THEM, given by the application: a universe by its number, as a
 * plugin keeps it, or by its value, as the API names it. A universe named that is not there is refused as the
 * application refuses it (404, the key of its words).
 */
interface PluginUniverses {
    /** The number of the universe [value]; refused of no such universe. */
    fun idOf(value: String): Long

    /** The value the API names the universe [id] by. */
    fun value(id: Long): String
}

/**
 * WHAT A PLUGIN KEEPS OF THE UNIVERSES, declared as a Spring bean: the application never lets go of a universe a plugin
 * keeps something of as unused.
 */
fun interface UniversesHeld {
    /** Of the universes [ids], those the plugin keeps something of: read by their keys. */
    fun held(ids: Collection<Long>): Set<Long>
}

/**
 * The universe [from] merged into [into], told by the application once the dictionary keeps it: what a plugin keeps of
 * [from] by its number is of [into].
 */
data class UniverseMergeEvent(val from: Long, val into: Long)

/**
 * The normalized character [from] merged into [into] — two entries of the catalogues found one character —, told by the
 * application once the dictionary keeps it and the works' answers on [from] are [into]'s: what a plugin keeps of [from]
 * by its number, alone or in a pairing, is of [into].
 */
data class CharacterMergeEvent(val from: Long, val into: Long)
