package io.github.vlsergey.recommend4me.suggestion

import java.util.Collections
import java.util.IdentityHashMap

/**
 * THE TAGS AS THE SUGGESTERS' KEYS: the one place the model's side turns the number of a tag into the string key of a
 * value the generic API of the suggesters reads ([SuggestionTask.valueKeys], [SuggestionTask.contextKeys]) and the keys
 * a model kept chooses from back into tags (owner, 2026-12-10: "fix the API and the model and the card"). That API
 * serves every facet alike and stays a string's; what the model's side reads of the tags of the works — the sites' tags
 * bound to them, the tags of the universes a work may not have, the tags' names, the marks of the characters — is held
 * by the tags' numbers up to here. A key that is no number — a word a model fitted before the tags were numbers still
 * chooses from — is no tag: dropped as it comes back, no chance of it given ([FacetData.chanced]).
 */
internal object TagKeys {
    /** The key of the [tag] the suggesters read. */
    fun key(tag: Long): String = tag.toString()

    /** The tag of a suggester's [key]; null of a key that is no tag. */
    private fun tag(key: String): Long? = key.toLongOrNull()

    /** The tags of the suggester's [keys], in their order, each once; a key that is no tag dropped. */
    fun tags(keys: Collection<String>): LongArray = keys.mapNotNullTo(LinkedHashSet(), ::tag).toLongArray()

    /** Of every one of the suggester's [keys], in their order, whether it is a tag. */
    fun areTags(keys: List<String>): BooleanArray = BooleanArray(keys.size) { tag(keys[it]) != null }

    /**
     * The vocabulary of a facet of tags of some works as the suggesters read it: every work's [examples] — the tags the
     * sites' tags of it are bound to —, and the tags of the universes each may not have ([barred], one set for every
     * work of the same universes: its keys made once of it, the works asked side by side).
     */
    fun vocabulary(examples: Map<Long, LongArray>, barred: ((Long) -> Set<Long>)?): Vocabulary {
        val keysOf = examples.mapValues { (_, tags) -> tags.map(::key) }
        return Vocabulary(
            emptyMap(),
            allowed = null,
            examples = { id -> keysOf[id].orEmpty() },
            barred = barred?.let(::keysOfSets),
        )
    }

    /** The [barred] tags of each work as keys: of every set of them its keys made once, however many works share it. */
    private fun keysOfSets(barred: (Long) -> Set<Long>): (Long) -> Set<String> {
        val made = Collections.synchronizedMap(IdentityHashMap<Set<Long>, Set<String>>())
        return { id -> barred(id).let { tags -> made.getOrPut(tags) { tags.mapTo(HashSet(), ::key) } } }
    }

    /** The vocabulary of a facet of tags a fitting learns from beside the works: every tag of [names] with its name. */
    fun named(names: Map<Long, String>): Vocabulary =
        Vocabulary(names.entries.associate { (tag, name) -> key(tag) to name }, allowed = null)
}
