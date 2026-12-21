package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.CardPart
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.api.model.LinkedItem
import io.github.vlsergey.recommend4me.api.model.Prediction
import io.github.vlsergey.recommend4me.api.model.SearchFit as ApiSearchFit
import io.github.vlsergey.recommend4me.api.model.SearchMatch
import io.github.vlsergey.recommend4me.api.model.TextRange
import io.github.vlsergey.recommend4me.api.model.Unavailable
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.model.Predicted
import io.github.vlsergey.recommend4me.rating.Rating
import io.github.vlsergey.recommend4me.search.SearchFit
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.StoredItem
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.ModelValues
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.TextPlace
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListGlances
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.stereotype.Component

/** The status belongs to this copy only, even when several sites share one card. */
internal val StoredItem.pageStatus: Unavailable?
    get() = unavailable?.let { Unavailable.valueOf(it.name) }

/** The standing grade of the work and its latest historical grade. */
data class Graded(val grade: Int?, val ratedAt: Instant?, val previousGrade: Int?, val previousVersion: String?)

/** The cards of works as the list shows them, read in batch: one query per table per source. */
@Component
class ItemCards(
    private val stores: Stores,
    private val works: Works,
    private val values: WorkValueReader,
    private val indexes: ListIndexes,
) {

    /** The predictions of the items [ids] of the [source] as the index of the list of the [type] keeps them. */
    fun predictions(type: TypeStore, source: String, ids: Collection<Long>): Map<Long, Predicted> =
        indexes.of(type.id).searching { ListPredictions.of(it, source, ids) }

    /** The grades seen by each item of one source. */
    fun graded(ratings: List<Rating>): Map<Long, Graded> =
        ratings
            .groupBy { it.itemId }
            .mapValues { (_, list) ->
                val current = list.firstOrNull { it.current }
                val earlier = list.filterNot { it.current }.maxByOrNull { it.ratedAt }
                Graded(current?.grade, current?.ratedAt, earlier?.grade, earlier?.version)
            }

    /**
     * Of the items [members], their site's values and, of the facets the model works out, the values the list keeps
     * them given beside the site's ([ListFacetValues]): what a card shows, no chain of the models run for it (user,
     * 2026-11-17).
     */
    private fun listRead(type: TypeStore, members: Collection<ItemKey>): MembersRead {
        val listed = ListFacetValues.of(indexes.of(type.id), members)
        val facets = HashMap<ItemKey, Map<String, List<String>>>()
        val given = HashMap<ItemKey, Map<String, List<ValueKey>>>()
        members
            .groupBy { it.source }
            .forEach { (source, items) ->
                val s = type.source(source) ?: return@forEach
                s.items.facetsOf(items.map { it.id }).forEach { (id, f) -> facets[ItemKey(source, id)] = f }
                val worked = s.schema.facets.filter { it.infer && it.filter }
                items.forEach { m ->
                    val site = facets[m].orEmpty()
                    val kept = listed[m].orEmpty()
                    given[m] =
                        worked
                            .associate { def ->
                                val own = site[def.key].orEmpty()
                                val values = kept[filterId(s, def)].orEmpty().filter { it !in own }
                                def.key to s.kinds.of(def.key).readAll(values)
                            }
                            .filterValues { it.isNotEmpty() }
                }
            }
        return MembersRead(facets, emptyMap(), given)
    }

    /**
     * The cards of [keys] of one content type, whole, in their order: what their sites' databases say ([ofSites]), then
     * their facets ([withFacets]). Every source's items are read in one go.
     */
    fun cards(
        type: TypeStore,
        keys: List<ItemKey>,
        clusters: WorkClusters = works.ofKeys(type, keys),
        /**
         * Every item of the works of [keys] read already, with the chances of the facets on a card at least; when null,
         * the values the list keeps of them ([listRead]).
         */
        members: MembersRead? = null,
        /**
         * The predictions made now of the works of [keys] — of a work the user opens
         * ([io.github.vlsergey.recommend4me.model.Scoring.scoreItem]).
         */
        predicted: Map<ItemKey, Predicted> = emptyMap(),
    ): List<ItemSummary> = withFacets(type, ofSites(type, keys, clusters, predicted), clusters, members)

    /**
     * THE CARDS AT A GLANCE, of the index of the list alone (owner, 2026-11-30: "first show what is in the card, then
     * load what is needed of the main database"): every one's title, date, numbers, prediction and chance of interest,
     * with what a search found in it — [matches], where in the work each is [places], the user's word on the snippet
     * [judged]; what its sites' databases say the interface reads apart ([CardPart.SITES], [ofSites], [facetsOf]).
     */
    fun glances(
        type: TypeStore,
        keys: List<ItemKey>,
        workKeys: Map<ItemKey, String>,
        matches: Map<ItemKey, io.github.vlsergey.recommend4me.search.SearchMatch>,
        places: Map<ItemKey, TextPlace>,
        judged: Map<ItemKey, SearchFit>,
    ): List<ItemSummary> {
        val held = ListGlances.of(indexes.of(type.id), keys)
        return keys.mapNotNull { key ->
            val glance = held[key] ?: return@mapNotNull null
            val store = type.source(key.source) ?: return@mapNotNull null
            // The index keeps a number by its id among the type's; a card, by its key within its source
            val byId = store.schema.numbers.associate { FeatureNames.numberId(store.source, it) to it.key }
            ItemSummary(
                source = key.source,
                item = key.id,
                work = workKeys.getValue(key),
                title = glance.title,
                updatedAt = glance.updated.atOffset(ZoneOffset.UTC),
                numbers = glance.numbers.mapNotNull { (id, value) -> byId[id]?.let { it to value } }.toMap(),
                prediction = glance.prediction?.let(::Prediction),
                modelInterest = glance.interest,
                searchMatch = matches[key]?.let { searchMatch(it, places[key] ?: TextPlace()) },
                searchFit = judged[key]?.let { ApiSearchFit.valueOf(it.name) },
                partial = CardPart.SITES,
            )
        }
    }

    /**
     * The cards of [keys] as their sites' databases say them, in their order — every one but its facets
     * ([CardPart.FACETS], [withFacets]); the parameters as of [cards].
     */
    fun ofSites(
        type: TypeStore,
        keys: List<ItemKey>,
        clusters: WorkClusters = works.ofKeys(type, keys),
        predicted: Map<ItemKey, Predicted> = emptyMap(),
    ): List<ItemSummary> {
        val out = HashMap<ItemKey, ItemSummary>()
        val all = keys.flatMap { clusters.members(it) }.distinct()
        val read = CardsRead(type, clusters, headsOf(all), picturesOf(all), predicted)
        keys
            .groupBy { it.source }
            .forEach { (source, list) ->
                val store = stores.source(source) ?: return@forEach
                out += SourceCards(store, source, list.map { it.id }, read).cards()
            }
        return keys.mapNotNull { out[it] }
    }

    /** The [cards] with their facets, whole ([facetsOf]). */
    fun withFacets(
        type: TypeStore,
        cards: List<ItemSummary>,
        clusters: WorkClusters,
        members: MembersRead?,
    ): List<ItemSummary> {
        val facets = facetsOf(type, cards.map { ItemKey(it.source, it.item) }, clusters, members)
        return cards.map { it.copy(facets = facets[ItemKey(it.source, it.item)].orEmpty(), partial = null) }
    }

    /**
     * The facets on the cards of [keys]: of every item of their works, its site's values and of the facets the model
     * works out the values the list keeps it given ([listRead]) — or the [members] read already, with their chances.
     */
    fun facetsOf(
        type: TypeStore,
        keys: List<ItemKey>,
        clusters: WorkClusters = works.ofKeys(type, keys),
        members: MembersRead? = null,
    ): Map<ItemKey, List<ItemFacet>> {
        val read = members ?: listRead(type, keys.flatMap { clusters.members(it) }.distinct())
        val facets = HashMap<ItemKey, List<ItemFacet>>()
        keys
            .groupBy { it.source }
            .forEach { (source, list) ->
                val store = stores.source(source) ?: return@forEach
                facets += SourceFacets(type, store, source, list.map { it.id }, clusters, read).facets()
            }
        return facets
    }

    /** The heads of every member with its title as the user corrected it, to name the linked items. */
    private fun headsOf(members: List<ItemKey>): Map<ItemKey, Pair<StoredItem, String>> =
        members
            .groupBy { it.source }
            .flatMap { (source, list) ->
                val store = stores.source(source) ?: return@flatMap emptyList()
                store.items.heads(list.map { it.id }).map { (id, head) ->
                    ItemKey(source, id) to (head to head.title)
                }
            }
            .toMap()

    /**
     * The pictures of every member — how many, and whether there is a cover: the cover of a work is any of its items'.
     */
    private fun picturesOf(members: List<ItemKey>): Map<ItemKey, Pair<Int, Boolean>> =
        members
            .groupBy { it.source }
            .flatMap { (source, list) ->
                stores
                    .source(source)
                    ?.pictures
                    ?.countsOf(list.map { it.id })
                    ?.map { (id, count) -> ItemKey(source, id) to count }
                    .orEmpty()
            }
            .toMap()

    /**
     * What the cards of every source of one request read together: the [heads] and the [pictures] of every member of
     * the works shown.
     */
    private class CardsRead(
        val type: TypeStore,
        val clusters: WorkClusters,
        val heads: Map<ItemKey, Pair<StoredItem, String>>,
        val pictures: Map<ItemKey, Pair<Int, Boolean>>,
        /** The predictions made now of the works shown, over those the index of the list keeps. */
        val predicted: Map<ItemKey, Predicted>,
    )

    /**
     * The facets on the cards of the items [ids] of one source: of every item of their works its site's values and
     * chances or the values given it ([read]), the user's word, the values' names and what the catalogue says of them,
     * read once for them all.
     */
    private inner class SourceFacets(
        private val type: TypeStore,
        private val store: SourceStore,
        private val source: String,
        private val ids: List<Long>,
        private val clusters: WorkClusters,
        private val read: MembersRead,
    ) {
        private val facets = ids.mapNotNull { id -> read.facets[ItemKey(source, id)]?.let { id to it } }.toMap()
        private val corrections = store.corrections.facetsOf(ids)
        private val onCard = store.schema.facets.filter { it.onCard }.map { it.key }.toSet()
        // The chances of the facets on a card alone, made now of these works with every other item of theirs
        private val chances = ids.mapNotNull { id -> read.chances[ItemKey(source, id)]?.let { id to it } }.toMap()
        // Of every facet on a card, every value the cards may show: their items' and their other items', given and
        // chanced, and answered on
        private val shownKeys = onCard.associateWith { facet ->
            ids.flatMap { id ->
                    clusters.members(ItemKey(source, id)).flatMap { m ->
                        store.kinds.of(facet).readAll(read.facets[m]?.get(facet).orEmpty()) +
                            ModelValues.named(read.chances[m]?.get(facet)) +
                            read.given?.get(m)?.get(facet).orEmpty()
                    } + corrections[id].orEmpty().filter { c -> c.facet == facet }.map { c -> c.key }
                }
                .toSet()
        }
        private val names = shownKeys.mapValues { (facet, keys) -> store.namesOfValues(facet, keys) }
        // What the catalogue says of them, read once for every card: a value it says nothing of told so, not asked
        // again
        private val described = shownKeys.mapValues { (facet, keys) ->
            store.descriptions(facet, keys).let { d -> keys.associateWith { d[it] } }
        }

        /** The facets on the card of every item, by its key. */
        fun facets(): Map<ItemKey, List<ItemFacet>> = ids.associate { id ->
            val key = ItemKey(source, id)
            val work = values.ofWork(type, clusters, key, facets[id].orEmpty(), chances[id], onCard, read)
            key to values.facets(store, work, corrections[id].orEmpty(), names, described = described) { it in onCard }
        }
    }

    /**
     * The cards of the items [ids] of one source but their facets ([CardPart.FACETS]), every table of it read once for
     * them all.
     */
    private inner class SourceCards(
        private val store: SourceStore,
        private val source: String,
        private val ids: List<Long>,
        private val read: CardsRead,
    ) {
        private val type = read.type
        private val numbers = store.items.numbersOf(ids)
        // The numbers the source declares alone, as the index of the list keeps them: one it does not has no name to
        // be shown by
        private val declared = store.schema.numbers.mapTo(HashSet()) { it.key }
        private val ratings = store.ratings.ofItems(ids)
        private val graded = graded(ratings)
        // As the index of the list keeps them, but those made now of the work opened
        private val predicted =
            predictions(type, source, ids) + read.predicted.filterKeys { it.source == source }.mapKeys { it.key.id }
        private val heldOut = type.heldOut.scores(source, ids)
        private val interest = store.interest.ofItems(ids)
        private val signals = store.signals.ofItems(ids)

        /** The card of every item that has a head, by its key. */
        fun cards(): Map<ItemKey, ItemSummary> =
            ids.mapNotNull { id ->
                    val key = ItemKey(source, id)
                    read.heads[key]?.let { (head, title) -> key to card(key, head, title) }
                }
                .toMap()

        /** The card of the item [key] with its [head] and its [title] as the user corrected it. */
        private fun card(key: ItemKey, head: StoredItem, title: String): ItemSummary {
            val id = key.id
            val g = graded[id]
            val clusters = read.clusters
            return ItemSummary(
                partial = CardPart.FACETS,
                source = source,
                item = id,
                work = clusters.representative(key).toString(),
                title = title,
                version = head.version,
                unavailable = head.pageStatus,
                url = head.url,
                updatedAt = head.updatedAt.atOffset(ZoneOffset.UTC),
                numbers = numbers[id].orEmpty().filterKeys { it in declared },
                cover =
                    clusters
                        .members(key)
                        .firstOrNull { read.pictures[it]?.second == true }
                        ?.let { ItemRef(it.source, it.id) },
                pictureCount = read.pictures[key]?.first ?: 0,
                linked =
                    clusters.members(key).drop(1).mapNotNull { m ->
                        read.heads[m]?.let { (h, t) ->
                            LinkedItem(m.source, m.id, t, h.url, unavailable = h.pageStatus)
                        }
                    },
                grade = g?.grade,
                updatedAfterRating =
                    g?.ratedAt?.let { at ->
                        clusters.members(key).any { member ->
                            read.heads[member]?.first?.let { it.updatedAt != it.firstSeenAt && it.updatedAt > at } ==
                                true
                        }
                    } == true,
                previousGrade = g?.previousGrade,
                previousGradeVersion = g?.previousVersion,
                prediction = predicted[id]?.let { Prediction(it.score) },
                heldOut = heldOut[id]?.let { Prediction(it) },
                interest = interest[id]?.level,
                modelInterest = predicted[id]?.interest,
                signals = signals[id]?.takeIf { it.isNotEmpty() },
            )
        }
    }

    companion object {
        /** What a search found in a work, [m], and where in the work it is, [place]. */
        fun searchMatch(m: io.github.vlsergey.recommend4me.search.SearchMatch, place: TextPlace) =
            SearchMatch(
                field = m.field,
                byMeaning = m.byMeaning,
                text = m.text,
                highlights = m.highlights.map { (s, e) -> TextRange(s, e) },
                labelKey = place.labelKey,
                title = place.title,
                part = place.part,
            )
    }
}
