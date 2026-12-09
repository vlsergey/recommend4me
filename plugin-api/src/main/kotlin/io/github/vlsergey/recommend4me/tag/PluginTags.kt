package io.github.vlsergey.recommend4me.tag

/**
 * THE TAGS OF THE DICTIONARY AS A PLUGIN READS THEM, given by the application: a tag by its number, as a plugin keeps
 * it, or by its key, as the API names it; their names and the order of their groups. A tag named that is not there is
 * refused as the application refuses it (404, the key of its words).
 */
interface PluginTags {
    /** The number of the tag [key]; refused of no such tag. */
    fun idOf(key: String): Long

    /** The key the API names the tag [id] by. */
    fun key(id: Long): String

    /** The tags [ids] by the names they are shown by; one that is no more by its key. */
    fun names(ids: Collection<Long>): Map<Long, String>

    /** The keys of the groups of the tags, in the order they are shown in. */
    fun groups(): List<String>
}

/**
 * The tag [from] of the field [facet] merged into [into], told by the application once the dictionary keeps it: what a
 * plugin keeps of [from] by its number or its key is of [into].
 */
data class TagMergeEvent(val facet: String, val from: Long, val into: Long)
