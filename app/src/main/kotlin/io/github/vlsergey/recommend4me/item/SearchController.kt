package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.SearchApi
import io.github.vlsergey.recommend4me.api.model.CatalogueEntryRef
import io.github.vlsergey.recommend4me.api.model.EntryValueRef
import io.github.vlsergey.recommend4me.api.model.FacetValueUse
import io.github.vlsergey.recommend4me.api.model.LinkedItem
import io.github.vlsergey.recommend4me.api.model.SearchJudgment
import io.github.vlsergey.recommend4me.api.model.SearchQuality
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagValueRef
import io.github.vlsergey.recommend4me.correction.FacetValues
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.search.SearchFit
import io.github.vlsergey.recommend4me.search.SearchJudgmentEvent
import io.github.vlsergey.recommend4me.search.SearchLearning
import io.github.vlsergey.recommend4me.search.SearchSnippet
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.tag.FoundEntry
import io.github.vlsergey.recommend4me.tag.NamedTag
import io.github.vlsergey.recommend4me.tag.TagFilter
import io.github.vlsergey.recommend4me.tag.TagFinding
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagShowing
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.tag.tagUniverse
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.json.JsonMapper

/**
 * WHAT THE USER FINDS BY WHAT IS TYPED: the works by a title or a page's address, the values of a facet by their names,
 * and the user's word on what the search of the list found, with how well it finds.
 */
@RestController
class SearchController(
    private val stores: Stores,
    private val learning: SearchLearning,
    private val json: JsonMapper,
    private val tags: Tags,
    private val tagFinding: TagFinding,
    private val showing: TagShowing,
    private val events: ApplicationEventPublisher,
    private val indexes: ListIndexes,
    /** The user's languages: of an entry of a catalogue, its label and description in the first that has them. */
    @Value("\${recommend4me.languages:ru,en}") private val languages: List<String>,
) : SearchApi {

    private fun Map<String, String>.first(): String? = languages.firstNotNullOfOrNull { this[it] }

    override fun judgeSearch(type: String, searchJudgment: SearchJudgment): ResponseEntity<Unit> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        val j = searchJudgment
        store.searchJudgments.judge(
            j.query,
            ItemKey(j.source, j.item),
            SearchSnippet(j.field, j.text),
            j.fit?.let { SearchFit.valueOf(it.name) },
            Instant.now(),
        )
        // The order of what a search finds is learnt of the judgments again, in the background
        events.publishEvent(SearchJudgmentEvent(type))
        return ResponseEntity.noContent().build()
    }

    /** The quality as the search's last fitting measured and kept: nothing worked out at the asking. */
    override fun getSearchQuality(type: String): ResponseEntity<SearchQuality> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        return store.searchFit.kept()?.let { ResponseEntity.ok(json.readValue(it.quality, SearchQuality::class.java)) }
            ?: ResponseEntity.noContent().build()
    }

    override fun fitSearch(type: String): ResponseEntity<Unit> {
        stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        learning.asked(type)
        return ResponseEntity.noContent().build()
    }

    override fun listFacetValues(
        source: String,
        facet: String,
        query: String?,
        limit: Int,
    ): ResponseEntity<List<FacetValueUse>> {
        val store = stores.source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")
        if (store.schema.facet(facet) == null)
            throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No field $facet of $source", "field" to facet)
        val piece = query?.trim()?.lowercase().orEmpty()
        val wanted = limit.coerceIn(1, MAX_VALUES)
        val values =
            if (facet in store.tagFacets) tagValues(store, piece, wanted) else siteValues(store, facet, piece, wanted)
        return values?.let { ResponseEntity.ok(it) } ?: Refusal.NO_SITE_TAGS.notFound("No source has tags")
    }

    /**
     * Of a facet of tags: the normalized tags, found by the names on this site, on any, then by meaning
     * ([TagFinding.findOrNew]); when none goes by the name typed, the entries of the catalogues after them — a new tag
     * each ([TagFinding.findOrNew]). Null when there are no tags to find.
     */
    private fun tagValues(store: SourceStore, piece: String, wanted: Int): List<FacetValueUse>? {
        val scope = tags.scope() ?: return null
        // A tag the user ignores is not offered to add
        return if (piece.isEmpty()) uses(tags.list(scope, TagFilter(ignored = false), 0, wanted).second)
        else {
            val found = tagFinding.findOrNew(scope, store.id, piece, wanted)
            val used = uses(found.mapNotNull { it.tag }).associateBy { it.key }
            found.mapNotNull { f -> f.tag?.let { used[it.stats.key] } ?: f.entry?.let(::newTag) }
        }
    }

    /**
     * The tags [found] as values to add, each with its group and the universe it is of — the interface marking a tag of
     * a universe none of the work's.
     */
    private fun uses(found: List<NamedTag>): List<FacetValueUse> {
        val universes = showing.universeNames(found.flatMap { it.sort.universeIds })
        return found.mapNotNull { t ->
            TagRepository.idOf(t.stats.key)?.let { tag ->
                FacetValueUse(
                    key = t.stats.key,
                    ref = TagValueRef(tag = tag),
                    name = t.name.name,
                    items = t.stats.counts.works,
                    group = TagGroupKey.forValue(t.sort.group),
                    tagUniverses = t.sort.universes.map { tagUniverse(it, universes) }.takeIf { it.isNotEmpty() },
                )
            }
        }
    }

    /** An entry [e] of a catalogue offered as a new tag. */
    private fun newTag(e: FoundEntry) =
        FacetValueUse(
            key = NEW_TAG + e.catalogue + ":" + e.entry.id,
            name = e.entry.labels.first() ?: e.entry.id,
            items = 0,
            ref =
                EntryValueRef(
                    entry = CatalogueEntryRef(e.catalogue, e.entry.id, e.entry.url, e.entry.descriptions.first())
                ),
        )

    /** Of any other facet, its values whose name or key holds the [piece] typed. */
    private fun siteValues(store: SourceStore, facet: String, piece: String, wanted: Int): List<FacetValueUse> {
        val type = stores.typeOf(store.id)
        return FacetValues.of(
                store,
                type.takeIf { it.type.universes }?.universes,
                indexes.of(type.id),
                facet,
                piece,
                wanted,
            )
            .mapNotNull {
                // A value read as its facet's kind; a key that is none of it — kept by an older version — left out
                store.kinds.read(facet, it.key)?.let { read ->
                    FacetValueUse(
                        key = it.key,
                        name = it.name,
                        items = it.items,
                        nameKey = it.nameKey,
                        ref = read.found,
                    )
                }
            }
    }

    override fun lookupItems(type: String, address: String): ResponseEntity<List<LinkedItem>> {
        val typeStore = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        return ResponseEntity.ok(at(typeStore, address.trim()))
    }

    /**
     * The items of the type at the [address] of a work's page — what the user pastes from the site —, of every source
     * that reads it, by the key of the item: never a piece of the title, which read every item of a source
     * (2026-11-30).
     */
    private fun at(typeStore: TypeStore, address: String): List<LinkedItem> =
        typeStore.sources.mapNotNull { s ->
            val site = runCatching { s.source.siteIdOf(address) }.getOrNull() ?: return@mapNotNull null
            val id = s.items.idOf(site) ?: return@mapNotNull null
            val head = s.items.find(id) ?: return@mapNotNull null
            LinkedItem(s.id, id, head.title, head.url, unavailable = head.pageStatus)
        }

    private companion object {
        /** The key a new tag of an entry of a catalogue is offered by: no tag's ([FacetValueUse.entry]). */
        const val NEW_TAG = "new:"

        /** The most values of a facet found by a name at once. */
        const val MAX_VALUES = 500
    }
}
