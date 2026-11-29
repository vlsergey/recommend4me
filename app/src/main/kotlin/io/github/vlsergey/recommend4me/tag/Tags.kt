package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.rating.Grades
import io.github.vlsergey.recommend4me.work.WorkClusters
import java.time.Instant
import kotlin.concurrent.withLock
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import tools.jackson.databind.json.JsonMapper

/** How many works have a site's tag: all of them, the graded, the liked. */
class Uses {
    var works = 0
    var graded = 0
    var liked = 0
}

/** The user merged, named, linked or told apart tags of a content type: what the works have changed. */
data class TagChangeEvent(val type: String)

/** A site's tag bound to a normalized tag: its source, the site's key of it, its name there, its works. */
class TagVariant(val site: SiteTagRef, val name: String, val uses: Uses)

/**
 * A normalized tag: its key (its id written out), the sites' tags bound to it, its works, and the graded works the user
 * said have it not ([rejected]). A work is in the sets once, by the item that names it ([WorkClusters.representative]),
 * whatever items of it have the tag.
 */
class TagStats(val key: String) {
    val variants = LinkedHashMap<SiteTagRef, TagVariant>()
    val items = HashSet<ItemKey>()
    val graded = HashSet<ItemKey>()
    val liked = HashSet<ItemKey>()
    val rejected = HashSet<ItemKey>()

    /**
     * How many works have it, graded and liked among them: of the sets when counted, as kept when read ([Tags.stats]).
     */
    var counts = Counts(0, 0, 0)

    /** The sources whose site's tags are bound to it, of works or of none: of its [variants]. */
    val sources: List<String>
        get() = variants.keys.map { it.source }.distinct()

    val id: Long
        get() = TagRepository.idOf(key)!!

    fun variant(site: SiteTagRef, name: String) = variants.getOrPut(site) { TagVariant(site, name, Uses()) }
}

/**
 * A tag named, with the tags directly above and under it, named, the entries of the catalogues it is bound to, the one
 * bound first first, and what its sites' tags' own pages say it means ([descriptions], read for one tag alone) — and
 * the sites whose word on it is asked of the browser, not come yet ([awaitedDescriptions]).
 */
class NamedTag(
    val stats: TagStats,
    val name: ShownName,
    val explicit: String?,
    val parents: List<Pair<String, String>> = emptyList(),
    val children: List<Pair<String, String>> = emptyList(),
    val entries: List<BoundEntry> = emptyList(),
    val descriptions: List<SiteDescription> = emptyList(),
    val awaitedDescriptions: List<String> = emptyList(),
    val offers: List<CatalogueOffer> = emptyList(),
    /** The user ignores it: kept with its works, not read by the model of the grades. */
    val ignored: Boolean = false,
    /** It keeps its works out of the library ([KeptOutWorks]). */
    val keepsOut: Boolean = false,
)

/** The entry of a catalogue a tag is bound to, as the catalogue gave it when last asked. */
class BoundEntry(val catalogue: String, val entry: TagEntry) {
    /** Every name of it in every language kept: the label and the aliases — a tag is found by any of them. */
    val names: List<String>
        get() = (entry.labels.values + entry.aliases.values.flatten()).distinct()
}

/** What a site says one of its tags means: the site's tag and the text. */
class SiteDescription(val site: SiteTagRef, val text: String)

/**
 * What the sites say a tag's sites' tags mean ([read]), and the sites asked for their word, not come yet ([awaited]).
 */
class SiteDescriptions(val read: List<SiteDescription> = emptyList(), val awaited: List<String> = emptyList())

/** An entry a catalogue found, and the tags bound to it already: their keys and names. */
class FoundEntry(val catalogue: String, val entry: TagEntry, val tags: List<Pair<String, String>>)

/** What the user said a tag is to another. */
enum class TagRelation {
    NONE,

    /** One tag: a site's tag bound to it, or a tag merged into it. */
    MERGED,

    /** Under it: a work with this one has the other. */
    CHILD,

    /** Above it: a work with the other has this one. */
    PARENT,

    /** A different tag, not offered as alike. */
    DIFFERENT,

    /** Under it through other tags: read only — said of the tags between. */
    DESCENDANT,

    /** Above it through other tags: read only — said of the tags between. */
    ANCESTOR,
}

/**
 * THE NORMALIZED TAGS OF A CONTENT TYPE ([TagRepository]), AS READ. Every site's tag is bound to a normalized tag
 * ([TagNormalization]); the user merges, names and links them ([TagEditing]), binds them to the entries of catalogues
 * ([TagEntries]); the application only offers tags alike by the meaning of their names ([SimilarTags]) and the offers
 * of their graph ([HierarchyOffers]); it merges nothing by itself.
 *
 * A tag is shown by the name the user gave it, else by its most used name on the sites ([TagNaming]): worked out after
 * the works and their grades change and kept with its statistics ([TagRenaming]); nothing is kept in memory.
 */
@Service
class Tags(
    private val normalization: TagNormalization,
    private val events: ApplicationEventPublisher,
    private val plugins: Plugins,
    /** The languages a tag's entry is asked in, the user's first: its label in the first that has one names the tag. */
    @Value("\${recommend4me.languages:ru,en}") private val languages: List<String>,
    private val json: JsonMapper,
) {

    /** What the tags are read over: every source of every type with a layer of tags; null when none has one. */
    fun scope(): TagScope? = normalization.scope()

    /**
     * The normalized tags [which] asks for as kept in the dictionaries: their sites' tags with their names and works,
     * their works as last counted ([TagRenaming], in the background) — no work read now, no sets of works.
     */
    fun stats(scope: TagScope, which: Which<Long>): Map<String, TagStats> {
        val out = HashMap<String, TagStats>()
        val siteTags = scope.tags.stats.siteTags(which)
        val unnamed = unnamedOf(scope, siteTags)
        siteTags.forEach { r ->
            val t = out.getOrPut(TagRepository.key(r.normalized)) { TagStats(TagRepository.key(r.normalized)) }
            // A site's tag no work has now is a variant all the same, of no works (user, 2026-11-13): a tag keeping its
            // works out has none ever, and a tag shown without the sites' tags bound to it is a number that tells
            // nothing. Named as its site names it, of its key when the site names it not
            t.variants[r.site] =
                TagVariant(
                    r.site,
                    r.name ?: unnamed[r.site] ?: r.site.tag,
                    Uses().apply {
                        works = r.counts.works
                        graded = r.counts.graded
                        liked = r.counts.liked
                    },
                )
        }
        scope.tags.stats.counts(which).forEach { (id, c) ->
            out.getOrPut(TagRepository.key(id)) { TagStats(TagRepository.key(id)) }.counts = c
        }
        val ids =
            when (which) {
                is Which.Keys -> which.keys.filter(scope.tags::exists)
                is Which.Every -> scope.tags.ids(which.reads)
            }
        ids.forEach { id ->
            out.getOrPut(TagRepository.key(id)) { TagStats(TagRepository.key(id)) }
        }
        return out
    }

    /**
     * The names the sites give their tags of no works counted — no name kept with them — read of every site's
     * dictionary in one go a site.
     */
    private fun unnamedOf(scope: TagScope, siteTags: List<SiteTagCount>): Map<SiteTagRef, String> =
        siteTags
            .filter { it.name == null }
            .groupBy({ it.site.source }, { it.site.tag })
            .flatMap { (source, tags) ->
                val s = scope.source(source)
                val facet = s?.let { normalization.siteFacetOf(it, scope.facet) }
                if (s == null || facet == null) emptyList()
                else s.items.facetNames(facet, tags).map { (tag, name) -> SiteTagRef(source, tag) to name }
            }
            .toMap()

    /**
     * The works of the tags [keys]: by a site's tag bound to them, or by the user's word — a read of those alone, by
     * their keys: the sites' tags bound to them by the index of the bindings, the answers by the index of the values.
     */
    fun itemsOf(scope: TagScope, facet: String, keys: Collection<String>): Set<ItemKey> {
        val ids = keys.mapNotNull(TagRepository::idOf).toSet()
        if (ids.isEmpty()) return emptySet()
        val wanted = keys.toSet()
        val sites = scope.tags.stats.siteTags(Which.of(ids)).groupBy({ it.site.source }, { it.site.tag })
        return scope.sources
            .flatMap { s ->
                val bySite =
                    normalization
                        .siteFacetOf(s, facet)
                        ?.let { f -> sites[s.id]?.let { s.items.itemsWith(f, it).values.flatten() } }
                        .orEmpty()
                val byUser = s.corrections.onValues.facetsWith(facet, wanted).filter { it.added }.map { it.itemId }
                (bySite + byUser).map { ItemKey(s.id, it) }
            }
            .toSet()
    }

    /**
     * What every tag of one reading is named, read whole by what [reads]: of [stats] — of those kept when not given.
     */
    fun naming(reads: WholeReads, scope: TagScope, stats: Map<String, TagStats> = stats(scope, Which.every(reads))) =
        Naming(
            stats,
            scope.tags.stats.explicitNames(Which.every(reads)),
            scope.tags.entries.boundOfTags(Which.every(reads)),
            TagHierarchy(scope.tags.relations.parents(Which.every(reads))),
            scope.tags.ignoring.tags(),
            scope.tags.keepOut.tags(),
            languages,
        )

    /**
     * What the tags [ids] are named, and the tags above and under them: their statistics, names, entries and links read
     * by their keys alone — a page of the list, one tag.
     */
    fun namingOf(scope: TagScope, ids: Collection<Long>): Naming {
        val links = scope.tags.relations.parents(Which.of(ids))
        val related = (links.keys + links.values.flatten()).mapNotNull(TagRepository::idOf)
        val all = (ids + related).distinct()
        return Naming(
            stats(scope, Which.of(all)),
            scope.tags.stats.explicitNames(Which.of(all)),
            scope.tags.entries.boundOfTags(Which.of(all)),
            TagHierarchy(links),
            // Of the tags named alone: not every tag the user ignores or keeps works out by
            scope.tags.ignoring.tagsOf(all),
            scope.tags.keepOut.tagsOf(all),
            languages,
        )
    }

    /**
     * What the sites' own pages say the sites' tags of [t] mean, in the order of its sites' tags. A site's tag not
     * described yet is asked of the browser, once
     * ([Source.describing][io.github.vlsergey.recommend4me.source.Source.describing]): the request is written, not
     * waited for — the sites whose word is awaited told.
     */
    private fun descriptionsOf(scope: TagScope, facet: String, t: TagStats): SiteDescriptions {
        val bySource = t.variants.keys.groupBy { it.source }
        val awaited = ArrayList<String>()
        val read =
            scope.sources
                .filter { it.id in bySource }
                .flatMap { s ->
                    val siteFacet = normalization.siteFacetOf(s, facet) ?: return@flatMap emptyList()
                    val tags = bySource.getValue(s.id).map { it.tag }
                    val found = s.items.facetDescriptions(siteFacet, tags)
                    val wanted = s.source.describing(siteFacet, tags.filter { it !in found })
                    if (wanted.isNotEmpty() && s.writing.withLock { s.wanted.want(wanted, Instant.now()) }.isNotEmpty())
                        awaited += s.id
                    found.map { (tag, text) -> SiteTagRef(s.id, tag) to text }
                }
                .toMap()
        return SiteDescriptions(
            t.variants.keys.mapNotNull { site -> read[site]?.let { SiteDescription(site, it) } },
            awaited,
        )
    }

    /**
     * The tags of a type with their names, the most used first; [query] — of a name of theirs on a site, the user's or
     * its entry's, any case; [with] — the sites a tag is used on and the catalogues it is bound to an entry of, every
     * one; [without] — none of them ([sources]); [ignored] — the tags the user ignores alone, or those not; either when
     * null.
     */
    fun list(
        scope: TagScope,
        query: String?,
        with: Set<String> = emptySet(),
        without: Set<String> = emptySet(),
        ignored: Boolean? = null,
        offset: Int,
        limit: Int,
    ): Pair<Int, List<NamedTag>> {
        val filter = TagFilter(query, with, without, ignored)
        val ids = scope.tags.list.page(filter, offset, limit)
        val n = namingOf(scope, ids)
        return scope.tags.list.count(filter) to ids.mapNotNull { n.stats[TagRepository.key(it)]?.let(n::named) }
    }

    /**
     * What a tag may come from: the sites of every type that have the free tags, then the catalogues tags are bound to
     * entries of.
     */
    fun sources(scope: TagScope, facet: String): List<String> =
        scope.sources.filter { normalization.siteFacetOf(it, facet) != null }.map { it.id } +
            plugins.tagCatalogues.map { it.id }

    /**
     * The tag [tag] named, with what its sites say it means and the other tags the catalogues offer above or under
     * ([TagCardOffers]): the tag and those of its offers read by their keys alone ([namingOf]).
     */
    fun one(scope: TagScope, facet: String, tag: String): NamedTag? {
        val id = TagRepository.idOf(tag) ?: return null
        val links = TagCardOffers.linksOf(scope, json, tag)
        val n = namingOf(scope, listOf(id) + links.flatMap { it.tags }.mapNotNull(TagRepository::idOf))
        return n.stats[tag]?.let {
            n.named(it, descriptionsOf(scope, facet, it), TagCardOffers.of(scope, n, languages, tag, links))
        }
    }

    /** The works [items] read again — their chances, their search — and the model of the grades trained again. */
    fun told(scope: TagScope, items: Collection<ItemKey>) {
        items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            events.publishEvent(WorkChangeEvent(source, ids))
        }
        scope.types.forEach { events.publishEvent(TagChangeEvent(it)) }
    }

    companion object {
        /** A grade above the middle of the scale: of five, 4 and 5. */
        fun liked(grade: Int): Boolean = grade > (Grades.MIN + Grades.MAX) / 2.0
    }
}
