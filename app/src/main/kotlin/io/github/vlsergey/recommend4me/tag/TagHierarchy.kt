package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * THE TAGS UNDER OTHER TAGS, the user's word ([TagRelationRepository.parents]): a work with a tag has every tag above
 * it — shown on its card, read by the model; a work the user said has not a tag has not any tag under it either — not
 * shown, the model told so. The user's "has not" of a tag above wins over a "has" of a tag under it.
 */
class TagHierarchy(private val links: TagLinks) {
    /** Of every link read at once: child to its parents. */
    constructor(parents: Map<Long, Set<Long>>) : this(WholeLinks(parents))

    val empty: Boolean
        get() = links.empty

    fun parentsOf(tag: Long): Set<Long> = links.parentsOf(listOf(tag))[tag].orEmpty()

    fun childrenOf(tag: Long): Set<Long> = links.childrenOf(listOf(tag))[tag].orEmpty()

    /** Every tag above [tag], however far. */
    fun ancestors(tag: Long): Set<Long> = walk(tag, links::parentsOf)

    /** Every tag under [tag], however far. */
    fun descendants(tag: Long): Set<Long> = walk(tag, links::childrenOf)

    /**
     * [items] in their order, but every one of them above another before it: a tag above a tag is shown before it, its
     * own place by its chance kept otherwise — the likeliest first, of a parent less likely than its child the parent
     * put just before the child. [tag] tells an item's tag; an item of none stays in its place.
     */
    fun <T> parentsFirst(items: List<T>, tag: (T) -> Long?): List<T> {
        if (empty || items.size < 2) return items
        val out = LinkedHashSet<T>()
        // Being placed: a cycle, which the user's word never makes, would not loop
        val placing = HashSet<T>()
        fun place(item: T) {
            if (item in out || !placing.add(item)) return
            // Its ancestors among the items first, in the items' order
            val above = tag(item)?.let(::ancestors).orEmpty()
            if (above.isNotEmpty()) items.filter { tag(it) in above }.forEach(::place)
            out += item
        }
        items.forEach(::place)
        return out.toList()
    }

    /** Every tag [next] leads to from [from], however far: a level of them at a time. */
    private fun walk(from: Long, next: (Collection<Long>) -> Map<Long, Set<Long>>): Set<Long> {
        val out = LinkedHashSet<Long>()
        var level: Collection<Long> = next(listOf(from))[from].orEmpty()
        while (level.isNotEmpty()) {
            val fresh = level.filter { it != from && out.add(it) }
            level = if (fresh.isEmpty()) emptyList() else next(fresh).values.flatten().distinct()
        }
        return out
    }

    /**
     * The user's answers on the tags of a [facet] with what they say of the others: a "has" of a tag, a "has" of every
     * tag above it; a "has not", a "has not" of every tag under it — over any "has" of one. The answers of the other
     * facets as they are.
     */
    fun expand(facet: String, corrections: List<FacetCorrection>): List<FacetCorrection> {
        val own = corrections.filter { it.facet == facet }
        if (empty || own.isEmpty()) return corrections
        val rejected =
            own.filter { !it.added }.flatMap { a -> a.key.tag?.let { listOf(it) + descendants(it) }.orEmpty() }.toSet()
        val added = own.filter { it.added && it.key.tag !in rejected }
        val said = own.mapNotNull { it.key.tag }.toSet()
        val impliedAdded = added.flatMap { a -> a.key.tag?.let(::ancestors).orEmpty() }.toSet() - rejected - said
        val impliedRejected = rejected - own.filter { !it.added }.mapNotNull { it.key.tag }.toSet()
        val itemId = own.first().itemId
        return corrections.filter { it.facet != facet } +
            added +
            impliedAdded.map { FacetCorrection(itemId, facet, ValueKey.Tag(it), true, null) } +
            own.filter { !it.added } +
            impliedRejected.map { FacetCorrection(itemId, facet, ValueKey.Tag(it), false, null) }
    }

    /**
     * A work's tags with every tag above them, but those the user said it has not — [rejected], with every tag under
     * them.
     */
    fun close(keys: List<ValueKey>, rejected: Set<ValueKey>): List<ValueKey> {
        if (empty) return keys
        val kept = keys.filter { it !in rejected }
        val above = kept.flatMap { k -> k.tag?.let(::ancestors).orEmpty() }.map(ValueKey::Tag)
        return (kept + above.filter { it !in rejected }).distinct()
    }

    companion object {
        private val NONE = TagHierarchy(emptyMap())

        /**
         * An item's values of every facet, the user's answers applied ([Corrected.facets]) — of the facets of tags,
         * with what the tags above and under say ([hierarchies]: facet to its tags').
         */
        fun corrected(
            values: Map<String, List<ValueKey>>,
            corrections: List<FacetCorrection>,
            hierarchies: Map<String, TagHierarchy>,
            /** The facets of one value: a value the user added takes the place of every other ([Corrected.facets]). */
            single: Set<String> = emptySet(),
        ): Map<String, List<ValueKey>> {
            if (hierarchies.isEmpty()) return Corrected.facets(values, corrections, single)
            val expanded = hierarchies.entries.fold(corrections) { cs, (facet, h) -> h.expand(facet, cs) }
            var out = if (expanded.isEmpty()) null else Corrected.applied(values, expanded, single)
            for ((facet, h) in hierarchies) {
                val keys = (out ?: values)[facet]
                if (keys == null || h.empty) continue
                val rejected = expanded.filter { it.facet == facet && !it.added }.map { it.key }.toSet()
                if (out == null) out = LinkedHashMap(values)
                out[facet] = h.close(keys, rejected)
            }
            return out ?: values
        }
    }
}
