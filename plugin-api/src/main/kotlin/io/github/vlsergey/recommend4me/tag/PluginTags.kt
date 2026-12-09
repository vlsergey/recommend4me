package io.github.vlsergey.recommend4me.tag

/**
 * THE TAGS OF THE DICTIONARY AS A PLUGIN READS AND MAKES THEM, given by the application: a tag by its number, as a
 * plugin keeps it, or by its key, as the API names it; their names and the order of their groups; a normative tag an AI
 * agent makes. A tag named that is not there is refused as the application refuses it (404, the key of its words).
 */
interface PluginTags {
    /**
     * A new normative tag named [name], of the [group] (docs/tagging.md, section 2), of the universes [universes] by
     * their numbers — none of a general tag —, right under the tags [above] by their numbers, made by [saidBy] — the
     * agent, "<plugin>/<model>" (docs/tagging.md, section 2a) — and its universes bound by it: the agent's till the
     * owner says a word on it, then the owner's. Its number. Refused, nothing made: a blank name, a group that is none,
     * a tag of that name there already, any case (`tagNamed`), a universe or a tag above that is none, a general tag
     * under a tag of a universe (`tagGeneralUnderUniverse`).
     */
    fun make(name: String, group: String, universes: Collection<Long>, above: Collection<Long>, saidBy: String): Long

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
