package io.github.vlsergey.recommend4me.tag

/*
 * THE TREE OF THE TAGS AS THE SCREENS OF THE DICTIONARY OF TAGS ASK IT: by the key of a tag the dictionary's stats name
 * it by ([TagStats.key], [TagRepository.key]), the hierarchy asked by the tag's number. A key that is no tag's number
 * has no tag above or under it.
 */

/** The parents of the tag [key], by their keys. */
internal fun TagHierarchy.parentsOfKey(key: String): Set<String> = keysOf(key, ::parentsOf)

/** The children of the tag [key], by their keys. */
internal fun TagHierarchy.childrenOfKey(key: String): Set<String> = keysOf(key, ::childrenOf)

/** Every tag above the tag [key], however far, by their keys. */
internal fun TagHierarchy.ancestorsOfKey(key: String): Set<String> = keysOf(key, ::ancestors)

/** Every tag under the tag [key], however far, by their keys. */
internal fun TagHierarchy.descendantsOfKey(key: String): Set<String> = keysOf(key, ::descendants)

private fun keysOf(key: String, of: (Long) -> Set<Long>): Set<String> =
    TagRepository.idOf(key)?.let(of)?.mapTo(LinkedHashSet(), TagRepository::key).orEmpty()
