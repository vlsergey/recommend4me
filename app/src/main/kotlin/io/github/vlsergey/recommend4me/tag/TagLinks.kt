package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG_PARENT
import org.jooq.DSLContext
import org.jooq.Field

/** THE LINKS OF THE TAGS UNDER OTHER TAGS as a [TagHierarchy] reads them: the parents and the children of some tags. */
interface TagLinks {
    /** Whether no tag is under another. */
    val empty: Boolean

    /** The parents of each of the [tags] that has any: tag to its parents. */
    fun parentsOf(tags: Collection<String>): Map<String, Set<String>>

    /** The children of each of the [tags] that has any: tag to its children. */
    fun childrenOf(tags: Collection<String>): Map<String, Set<String>>

    /** What the links are, for a fingerprint of what is learnt from them: of every link. */
    fun signature(): String
}

/** THE LINKS OF SOME TAGS READ AROUND THEM ([KeyedLinks.around]), held: of some tags alone, of no fingerprint. */
private class LinksAround(private val held: WholeLinks) : TagLinks by held {
    override fun signature(): String = error("The fingerprint of the links is of every link: of WholeLinks alone")
}

/** EVERY LINK READ AT ONCE ([parents]: child to its parents): what a model fitted on every work reads. */
class WholeLinks(private val parents: Map<String, Set<String>>) : TagLinks {
    private val children: Map<String, Set<String>> =
        parents
            .flatMap { (c, ps) -> ps.map { it to c } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    override val empty: Boolean
        get() = parents.isEmpty()

    override fun parentsOf(tags: Collection<String>) = tags.mapNotNull { t -> parents[t]?.let { t to it } }.toMap()

    override fun childrenOf(tags: Collection<String>) = tags.mapNotNull { t -> children[t]?.let { t to it } }.toMap()

    override fun signature(): String =
        parents.entries.sortedBy { it.key }.joinToString(";") { (c, ps) -> c + ">" + ps.sorted().joinToString(",") }
}

/**
 * THE LINKS OF THE TAGS ASKED FOR ALONE, read by the keys of the links as they are asked — a level of the tags at a
 * time — and held for the life of the one reading that made it: a work's card, an answer, a page. Never every link.
 */
class KeyedLinks internal constructor(private val db: DSLContext) : TagLinks {
    private val parents = HashMap<String, Set<String>>()
    private val children = HashMap<String, Set<String>>()

    override val empty: Boolean by lazy { !db.fetchExists(NORMALIZED_TAG_PARENT) }

    override fun parentsOf(tags: Collection<String>) =
        read(tags, parents, NORMALIZED_TAG_PARENT.CHILD, NORMALIZED_TAG_PARENT.PARENT)

    override fun childrenOf(tags: Collection<String>) =
        read(tags, children, NORMALIZED_TAG_PARENT.PARENT, NORMALIZED_TAG_PARENT.CHILD)

    override fun signature(): String = error("The fingerprint of the links is of every link: of WholeLinks alone")

    /**
     * The links of every tag above the tags [up] and under the tags [down], read now a level at a time by the keys of
     * the links (owner, 2026-11-29: "an iterative reading in batches of the parts of this table asked for: their parent
     * tags, and the parents of the parents, and so on") — those read before not read again — and held after: for a
     * computation that reads nothing of the database, of a few works' tags. Of some tags alone: no fingerprint of it.
     */
    fun around(up: Collection<String>, down: Collection<String>): TagLinks {
        val parents = HashMap<String, MutableSet<String>>()
        fun walk(
            from: Collection<String>,
            next: (Collection<String>) -> Map<String, Set<String>>,
            link: (String, String) -> Unit,
        ) {
            var frontier = from.distinct()
            val seen = HashSet(frontier)
            while (frontier.isNotEmpty()) {
                val found = next(frontier)
                found.forEach { (tag, others) -> others.forEach { link(tag, it) } }
                frontier = found.values.flatten().filter(seen::add)
            }
        }
        walk(up, ::parentsOf) { child, parent -> parents.getOrPut(child) { HashSet() } += parent }
        walk(down, ::childrenOf) { parent, child -> parents.getOrPut(child) { HashSet() } += parent }
        return LinksAround(WholeLinks(parents))
    }

    /** Of the [tags], the other end of their links by the column [by]: those not read yet read, a batch a query. */
    @Synchronized
    private fun read(
        tags: Collection<String>,
        held: HashMap<String, Set<String>>,
        by: Field<Long?>,
        other: Field<Long?>,
    ): Map<String, Set<String>> {
        val missing = tags.filter { it !in held }.distinct()
        missing.chunked(BATCH).forEach { chunk ->
            val ids = chunk.mapNotNull(TagRepository::idOf)
            val found =
                db.select(by, other)
                    .from(NORMALIZED_TAG_PARENT)
                    .where(by.`in`(ids))
                    .fetch()
                    .groupBy(
                        { TagRepository.key(it.value1()!!) },
                        { TagRepository.key(it.value2()!!) },
                    )
            chunk.forEach { held[it] = found[it].orEmpty().toSet() }
        }
        return tags.mapNotNull { t -> held[t]?.takeIf { it.isNotEmpty() }?.let { t to it } }.toMap()
    }

    private companion object {
        /** The tags asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 500
    }
}
