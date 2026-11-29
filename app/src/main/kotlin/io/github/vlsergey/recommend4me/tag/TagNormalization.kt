package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.NameKey
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.item.SiteTagSynonymChangeEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.work.WorkClusters
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(TagNormalization::class.java)

/**
 * WHAT THE TAGS ARE READ OVER: every source of every content type with a layer of tags learnt from its site's tags —
 * books and games alike — and the one dictionary of them ([tags]); [facet] the key of the layer, one of every type (the
 * standard tags).
 */
class TagScope(val sources: List<SourceStore>, val tags: TagRepository, val facet: String) {
    /** The content types the tags are of: told when the tags change, their models trained again. */
    val types: Set<String> = sources.map { it.type }.toSet()

    /** The name of the scope in the log. */
    val id = "tags"

    fun source(id: String): SourceStore? = sources.firstOrNull { it.id == id }

    /** The id of the tag [key]; null of a key that is no tag, or of a tag that is no more. */
    fun existing(key: String): Long? = TagRepository.idOf(key)?.takeIf(tags::exists)

    /** The works of several items of the sources, read whole by what [reads] for the operation. */
    fun works(reads: WholeReads): WorkClusters =
        WorkClusters.of(sources.first().works.several.of(reads, sources.map { it.id }).values.toList())
}

/**
 * EVERY SITE'S TAG IS BOUND TO A NORMALIZED TAG ([TagRepository]). A site's tag seen first is bound to the normalized
 * tag the same site's tags of its name are bound to — "Магия" and "магия" of one site one tag — when there is exactly
 * one such; else to a new normalized tag of its own. THE TAGS OF DIFFERENT SITES MEAN DIFFERENT THINGS TILL THE USER
 * MERGES THEM (user, 2026-11-13): "Angst" of one site and of another are two tags, offered to be merged by their
 * likeness. A synonym the site names of one of its tags
 * ([ItemStore.setFacetValueSynonyms][io.github.vlsergey.recommend4me.source.ItemStore.setFacetValueSynonyms]) is a
 * site's tag of its own bound to the tag that one is bound to — once that one is bound, by a work that has it. From
 * then on the user binds it: merges tags, takes one out.
 */
@Component
class TagNormalization(private val stores: Stores, private val events: ApplicationEventPublisher) {

    /** The facet of the layer learnt from the sites' tags of a source; null for a source without one. */
    private fun layerOf(s: SourceStore): String? =
        s.schema.facets.firstOrNull { it.editable && it.examplesFrom != null }?.key

    /** Every source of every type with a layer of tags; null when none has one. */
    fun scope(): TagScope? {
        val sources = stores.types.flatMap { it.sources }.filter { layerOf(it) != null }
        val facet = sources.firstOrNull()?.let(::layerOf) ?: return null
        return TagScope(sources, sources.first().tags, facet)
    }

    /** The site's facet of tags of a source, the layer's [facet] learnt from it; null for a source without one. */
    fun siteFacetOf(s: SourceStore, facet: String): String? =
        s.schema.facets.firstOrNull { it.key == facet }?.examplesFrom

    /**
     * Every site's tag not bound yet bound now: every value of every source's facet of the sites' tags read — a work of
     * the queue reading everything ([io.github.vlsergey.recommend4me.task.WholeKind.NAME_TAGS]).
     */
    fun bindNew(reads: WholeReads) {
        val scope = scope() ?: return
        scope.sources.forEach { s ->
            val f = siteFacetOf(s, scope.facet) ?: return@forEach
            s.items.valueUses(reads, f).keys.chunked(BOUND_AT_ONCE).forEach { bind(scope, s, f, it.toSet()) }
        }
    }

    /**
     * The site's tags of the works [event] names bound at once, before anything reads the works: a work captured is
     * read with its tags. Read by their keys alone — their bindings, names and synonyms, the tags of their names
     * ([NameKey]) — never every binding or name of a site at a work written.
     */
    @Order(FIRST)
    @EventListener
    fun itemsChanged(event: SiteItemWriteEvent) {
        val scope = scope() ?: return
        val source = scope.source(event.source)
        val f = source?.let { siteFacetOf(it, scope.facet) }
        if (source == null || f == null) return
        val keys = source.items.facetsOf(event.ids).values.flatMap { it[f].orEmpty() }.toSet()
        // What their site told of the tags bound anew is done of them now: of the works written alone — a binding
        // of the queue's is of the tags it changed itself
        val bound = if (keys.isEmpty()) emptyList() else bind(scope, source, f, keys)
        if (bound.isNotEmpty()) events.publishEvent(SiteTagBindingChangeEvent(source.id, bound.toSet()))
    }

    /**
     * The synonyms a site named anew bound at once, of a tag bound already: the tags' names and vectors made of them
     * next. Of a tag not bound yet, none: its synonyms are bound with it, once a work has it.
     */
    @Order(FIRST)
    @EventListener
    fun synonymsSet(event: SiteTagSynonymChangeEvent) {
        val scope = scope() ?: return
        val source = scope.source(event.source)
        if (source == null || event.told.isEmpty() || siteFacetOf(source, scope.facet) != event.facet) return
        val made = bindSynonyms(scope, source.id, event.told)
        if (made > 0) log.info("{} synonyms of the sites' tags bound to normalized tags", made)
    }

    /** Of the [told] synonyms of the [source] (synonym to its tag), those of a tag bound bound with it; how many. */
    @Synchronized
    private fun bindSynonyms(scope: TagScope, source: String, told: Map<String, String>): Int {
        val bound = scope.tags.bindingsOf(source, told.keys + told.values)
        val now = Instant.now()
        var made = 0
        told.forEach { (synonym, key) ->
            val id = bound[key]
            if (id != null && synonym !in bound) {
                scope.tags.bind(SiteTagRef(source, synonym), id, now)
                made++
            }
        }
        return made
    }

    /**
     * The site's tags [keys] of the facet [facet] of the source [s] bound, the ones not bound yet, and their synonyms
     * with them. One at a time: two at once would make two tags of one name. The sites' tags bound anew.
     */
    @Synchronized
    private fun bind(scope: TagScope, s: SourceStore, facet: String, keys: Set<String>): List<String> {
        val bound = scope.tags.bindingsOf(s.id, keys)
        val fresh = keys.filter { it !in bound }
        if (fresh.isEmpty()) return emptyList()
        val binding = Binding(scope, s, facet, fresh)
        val made = binding.fresh() + binding.synonyms()
        log.info("{} tags of the sites bound to normalized tags", made)
        return fresh
    }

    /**
     * One binding of the site's tags [fresh] of the source [s], not bound yet, and what it reads of them by their keys:
     * their names, their synonyms either way, the normalized tags of those and of the site's tags of their names.
     */
    private class Binding(
        private val scope: TagScope,
        private val s: SourceStore,
        facet: String,
        private val fresh: List<String>,
    ) {
        private val now = Instant.now()
        private val names = s.items.facetNames(facet, fresh)

        /** Of a fresh tag that is a synonym of another, that one: synonym to the site's tag. */
        private val synonymOf = s.items.synonymsOf(facet, fresh)

        /** Of a fresh tag, its synonyms. */
        private val synonymsFor = s.items.synonymsFor(facet, fresh)

        private fun written(key: String) = (names[key] ?: key).trim()

        /**
         * The site's tags named alike each name of the fresh ones ([NameKey]) — and a key that is the name itself, of
         * no name of its own.
         */
        private val alike: Map<String, List<String>> = run {
            val written = fresh.map(::written).distinct()
            val named = s.items.keysNamedAlike(facet, written)
            written.associateWith { named[it].orEmpty() + it }
        }

        /** The normalized tags of the site's tags alike and of the synonyms either way. */
        private val bound: MutableMap<String, Long> =
            HashMap(
                scope.tags.bindingsOf(
                    s.id,
                    (alike.values.flatten() + synonymOf.values + synonymsFor.values.flatten()).toSet(),
                )
            )

        /** The normalized tags every name of the fresh ones is bound to, of this site alone, by the name's key. */
        private val byName: HashMap<String, MutableSet<Long>> =
            HashMap<String, MutableSet<Long>>().also { out ->
                alike.forEach { (name, keys) ->
                    val of = keys.mapNotNull(bound::get)
                    if (of.isNotEmpty()) out.getOrPut(NameKey.of(name)) { HashSet() } += of
                }
            }

        private fun bind(key: String, id: Long) {
            scope.tags.bind(SiteTagRef(s.id, key), id, now)
            bound[key] = id
        }

        /** The fresh tags bound; how many. */
        fun fresh(): Int {
            fresh.forEach { key -> bind(key, tagOf(key)) }
            return fresh.size
        }

        /**
         * The tag the site's tag [key] is bound to: a synonym of a tag bound already is that tag, a tag whose synonyms
         * are bound to exactly one tag that one; else by its name — the one tag of its name of the same site, or a new
         * one: a tag of another site of its name is another till the user merges them (user, 2026-11-13).
         */
        private fun tagOf(key: String): Long {
            val written = written(key)
            val name = NameKey.of(written)
            return synonymOf[key]?.let(bound::get)
                ?: synonymsFor[key].orEmpty().mapNotNull(bound::get).distinct().singleOrNull()
                ?: byName[name]?.singleOrNull()
                ?: scope.tags.create().also {
                    byName.getOrPut(name) { HashSet() } += it
                    scope.tags.stats.showAs(it, ShownName(written, NameRule.ALL))
                }
        }

        /** The synonyms of the fresh tags, not bound yet, bound with them; how many. */
        fun synonyms(): Int {
            var made = 0
            synonymsFor.forEach { (key, synonyms) ->
                val id = bound[key] ?: return@forEach
                synonyms
                    .filter { it !in bound }
                    .forEach {
                        bind(it, id)
                        made++
                    }
            }
            return made
        }
    }

    companion object {
        /** Before every other listener of the works: their sites' tags are bound before anything reads them. */
        const val FIRST = -100

        /** Of the start, before the other readers of the tags. */
        const val AFTER_NORMALIZATION = -5

        /** The site's tags bound at a time by a binding of every one. */
        const val BOUND_AT_ONCE = 10_000
    }
}
