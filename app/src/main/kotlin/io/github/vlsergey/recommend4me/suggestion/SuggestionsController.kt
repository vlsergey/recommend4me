package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.api.SuggestionsApi
import io.github.vlsergey.recommend4me.api.model.Candidate
import io.github.vlsergey.recommend4me.api.model.FacetSuggestions as ApiFacetSuggestions
import io.github.vlsergey.recommend4me.api.model.MentionQuote
import io.github.vlsergey.recommend4me.api.model.SuggestedValue
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TextRange
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.search.Search
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.CataloguePages
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.NameSpellings
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

fun ItemFacetSuggestions.toApi(store: SourceStore) =
    ApiFacetSuggestions(
        facet = facet.key,
        labelKey = I18nKeys.facetLabel(store.id, facet),
        suggested =
            store.descriptions(facet.key, suggested.map { it.key }).let { described ->
                suggested.map {
                    SuggestedValue(
                        key = it.key.text,
                        name = names[it.key] ?: it.key.text,
                        chance = it.chance,
                        nameKey = store.nameKey(facet.key, it.key),
                        description = described[it.key],
                        // Of the tags, the number an answer names the tag by
                        tag = it.key.tag,
                        // Of the universes, the number an answer names the universe by
                        universe = it.key.universe,
                        // Of the characters and the pairings, the numbers an answer names them by
                        character = it.key.character,
                        pairing = it.key.pairing?.toList(),
                    )
                }
            },
    )

@RestController
class SuggestionsController(
    private val stores: Stores,
    private val suggestions: FacetSuggestions,
    private val search: Search,
    private val candidates: WorkCandidates,
) : SuggestionsApi {

    /** The source of the [source] id when it has the [item]; refused when either is unknown. */
    private fun storeWith(source: String, item: Long): SourceStore {
        val store = stores.source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")
        if (store.items.find(item) == null) Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        return store
    }

    /** The request refused as of a [facet] the [source] suggests nothing of. */
    private fun noField(source: String, facet: String): Nothing =
        throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No suggested field $facet of $source", "field" to facet)

    override fun getSuggestions(source: String, item: Long): ResponseEntity<List<ApiFacetSuggestions>> {
        val store = storeWith(source, item)
        return ResponseEntity.ok(suggestions.ofItem(store, item).map { it.toApi(store) })
    }

    override fun getCandidates(
        source: String,
        item: Long,
        facet: String,
        limit: Int?,
        named: Int?,
        group: TagGroupKey?,
    ): ResponseEntity<List<Candidate>> {
        val store = storeWith(source, item)
        return candidates.candidates(store, item, facet, limit, named, group?.value)?.let {
            ResponseEntity.ok(candidatesOf(store, source, facet, it))
        } ?: noField(source, facet)
    }

    /** The [found] candidates of the [facet] as the interface shows them: with their pages, descriptions and names. */
    private fun candidatesOf(
        store: SourceStore,
        source: String,
        facet: String,
        found: ItemFacetCandidates,
    ): List<Candidate> {
        // A universe and a character are entries of a catalogue: their pages there, as the dictionary keeps them
        val type = stores.typeOf(source)
        val keys = found.candidates.map { it.key.text }
        val pages = if (type.type.universes) CataloguePages.pages(type.universes, facet, keys) else emptyMap()
        // And what it says of them: told apart by it when the names are alike
        val described = store.descriptions(facet, found.candidates.map { it.key })
        // And every name it goes by: found by any of them, as the work may name it
        val named = store.allNames(facet, found.candidates.map { it.key })
        // And how else they are spelled: a character, a pairing found as a site spells its Japanese names
        val spelled = facet in SPELLED
        // Of the tags, the group of each and the universe it is of, by their keys: a tag not in the dictionary — merged
        // into another since the model kept was fitted — has none, and is no candidate
        val ofTags = facet in store.tagFacets
        val sorts =
            if (!ofTags) emptyMap() else store.tags.sorts.of(Which.of(found.candidates.mapNotNull { it.key.tag }))
        val kept = found.candidates.filter { !ofTags || it.key.tag?.let(sorts::containsKey) == true }
        return kept.map {
            val key = it.key.text
            val sort = it.key.tag?.let(sorts::get)
            val name = found.names[it.key] ?: key
            val names = named[it.key]?.let { all -> (listOf(name) + all).distinct() }
            Candidate(
                key = key,
                // Of the tags, the number an answer names the tag by
                tag = it.key.tag,
                // Of the universes, the number an answer names the universe by
                universe = it.key.universe,
                // Of the characters and the pairings, the numbers an answer names them by
                character = it.key.character,
                pairing = it.key.pairing?.toList(),
                name = name,
                nameKey = store.nameKey(facet, it.key),
                chance = it.chance,
                mentions = it.mentions,
                named = it.named.takeIf { n -> n },
                url = pages[key],
                description = described[it.key],
                names = names,
                spellings = if (spelled) NameSpellings.of(names ?: listOf(name)) else null,
                group = sort?.let { s -> TagGroupKey.forValue(s.group) },
                tagUniverses = sort?.universeIds?.map(FandomRepository::value)?.takeIf { it.isNotEmpty() },
            )
        }
    }

    override fun getMentions(
        source: String,
        item: Long,
        facet: String,
        value: String,
    ): ResponseEntity<List<MentionQuote>> {
        val store = storeWith(source, item)
        return candidates.quoting(store, item, facet, value)?.let { ResponseEntity.ok(quotesOf(store, item, it)) }
            ?: noField(source, facet)
    }

    /** The passages of the item that name a value, found by its [quoting], as the interface shows them. */
    private fun quotesOf(store: SourceStore, item: Long, quoting: Quoting): List<MentionQuote> {
        val quotes =
            when (quoting) {
                is Quoting.InIndex -> search.quotes(store, item, quoting.names, quoting.of)
                is Quoting.Together -> search.quotesTogether(store, item, quoting.names, quoting.a, quoting.b)
                Quoting.None -> emptyList()
            }
        return quotes.map { q ->
            MentionQuote(
                text = q.text,
                highlights = q.highlights.map { TextRange(it.first, it.last + 1) },
                labelKey = q.place.labelKey,
                title = q.place.title,
                part = q.place.part,
            )
        }
    }

    companion object {
        /** The facets whose values are named as the sites spell them: the characters and the pairings of them. */
        private val SPELLED = UniverseFacet.CHARACTER_FACETS + UniverseFacets.PAIRINGS
    }
}
