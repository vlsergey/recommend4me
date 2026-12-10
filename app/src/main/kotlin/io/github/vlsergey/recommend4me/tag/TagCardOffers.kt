package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue

/**
 * THE OTHER TAGS THE CATALOGUES OFFER ABOVE AND UNDER ONE TAG, as its card shows them: the links of the tags' graph
 * kept with the offers ([HierarchyOffers.kept]) — worked out of every tag's entries in the queue of the computations
 * ([CatalogueGraph.links], [TagRenaming]) — that have the tag, the other tag of each and the way to it named by their
 * keys. Never the graph of every tag and every link of the catalogue's entries read for one card.
 */
internal object TagCardOffers {

    /** The links of the tags' graph kept by the work of the names ([TagRenaming]) with [tag] child or parent. */
    fun linksOf(scope: TagScope, json: JsonMapper, tag: String): List<HierarchyOffer> =
        scope.tags.relations
            .offers()
            ?.let { json.readValue<List<HierarchyOffer>>(it) }
            .orEmpty()
            .filter { it.kind == HierarchyKind.LINK && it.tags.size == 2 && tag in it.tags && it.catalogue != null }

    /**
     * The [links] of [tag] as the card offers them, the other tag named as [n] names it, the way by the labels of its
     * entries in the user's first of the [languages] that has one, read by their keys. Of a tag gone since — merged
     * into another — none; of two tags one above the other already, however far, none.
     */
    fun of(
        scope: TagScope,
        n: Naming,
        languages: List<String>,
        tag: String,
        links: List<HierarchyOffer>,
    ): List<CatalogueOffer> {
        // A link the user said since — the two tags related already, one above the other, by every tag above them read
        // by the keys of the links — offered no more at once
        val tags = links.flatMap { it.tags }.mapNotNullTo(HashSet(), TagRepository::idOf)
        val above = TagHierarchy(scope.tags.relations.keyed().around(tags, emptyList()))
        val open = links.filter { l ->
            val (child, parent) = l.tags
            child in n.stats &&
                parent in n.stats &&
                parent !in above.ancestorsOfKey(child) &&
                child !in above.ancestorsOfKey(parent)
        }
        if (open.isEmpty()) return emptyList()
        val kept = scope.tags.entries.keptEntries(Which.of(open.flatMap { it.way }.toSet()))
        fun label(ref: TagEntryRef) =
            kept[ref]?.labels?.let { labels -> languages.firstNotNullOfOrNull { labels[it] } } ?: ref.entry
        return open
            .map { l ->
                val (child, parent) = l.tags
                val above = child == tag
                val other = if (above) parent else child
                CatalogueOffer(
                    l.catalogue!!,
                    other,
                    n.shown(other),
                    if (above) TagRelation.PARENT else TagRelation.CHILD,
                    l.way.map(::label),
                )
            }
            .sortedWith(
                compareBy<CatalogueOffer> { it.relation }.thenBy { it.path.size }.thenBy { it.name.lowercase() }
            )
    }
}
