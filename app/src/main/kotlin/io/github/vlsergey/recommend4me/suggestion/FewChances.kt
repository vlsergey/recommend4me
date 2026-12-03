package io.github.vlsergey.recommend4me.suggestion

import java.util.AbstractMap.SimpleImmutableEntry

/**
 * THE CHANCES OF ONE WORK'S VALUES OF ONE FACET, by value: the few it is shown with — its own, the site's examples, the
 * rejected, the likely and the likeliest others, a dozen or so — in an array, a value looked for by going through them.
 * Of tens of thousands of works and six facets, a table each was half a million tables. Every value once.
 */
class FewChances(private val chances: Array<Chance>) : AbstractMap<String, Chance>() {

    override val size: Int
        get() = chances.size

    override fun get(key: String): Chance? {
        for (c in chances) if (c.key == key) return c
        return null
    }

    override fun containsKey(key: String): Boolean = get(key) != null

    override val values: Collection<Chance>
        get() = chances.asList()

    /** The values by their keys, in their order, made as they are asked for: a dozen or so. */
    override val entries: Set<Map.Entry<String, Chance>>
        get() = chances.mapTo(LinkedHashSet(chances.size)) { SimpleImmutableEntry(it.key, it) }
}
