package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ItemPrediction
import io.github.vlsergey.recommend4me.api.model.Prediction
import io.github.vlsergey.recommend4me.model.Explanations
import io.github.vlsergey.recommend4me.model.ReadWork
import io.github.vlsergey.recommend4me.model.Scoring
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.work.Works
import org.springframework.stereotype.Component

/**
 * WHAT THE MODELS MAKE OF THE WORK THE USER OPENS, each part read apart from the work itself ([ItemDetailsReader]) and
 * from the other, made on the spot (owner, 2026-11-19: "when we open the page, I want to begin marking"): its facets by
 * the chain of the facets' models ([facets]), its prediction by the model of the grades ([prediction]) — of its texts'
 * vectors made first where there are none, and of every item of the work in one chain a source.
 */
@Component
class ItemModelsReader(
    private val stores: Stores,
    private val plugins: Plugins,
    private val works: Works,
    private val values: WorkValueReader,
    private val sitesSay: SitesSay,
    private val texts: TextVectors,
    private val scoring: Scoring,
    private val explanations: Explanations,
) {
    /**
     * Every facet of the work of [key] as its screen shows it: the sites' values and what every site says of each
     * field, the drafts, the user's answers, the model's chances made now. Null of no such item.
     */
    fun facets(key: ItemKey): List<ItemFacet>? {
        val store = stores.source(key.source)?.takeIf { it.items.find(key.id) != null } ?: return null
        val type = stores.typeOf(key.source)
        val clusters = works.ofKeys(type, listOf(key))
        texts.encodeOwn(clusters.members(key))
        val members = values.membersRead(type, clusters.members(key), null)
        val corrections = store.corrections.facetsOf(key.id)
        val work = values.ofWork(type, clusters, key, store.items.facets(key.id), members.chances[key], read = members)
        return values.facets(
            store,
            work,
            corrections,
            valueNamesOf(store, work, corrections),
            sitesSay.of(type, store, clusters.fullestFirst(key)),
            empty = { it.editable },
            complete = store.corrections.completeSaidBy(key.id),
            marks = store.corrections.marks.ofMains(listOf(key.id))[key.id].orEmpty(),
        ) {
            true
        }
    }

    /**
     * The prediction of the work of [key] made now, of its facets' chances made now, and what moves it: part by part,
     * each of its reviews, pictures and parts; and the user's marks on other works its pictures and reviews are alike.
     * Null of no such item. Of a graded work, what a model that had not seen it says is read apart ([HeldOutModels]):
     * it is fitted for the asking.
     */
    fun prediction(key: ItemKey): ItemPrediction? {
        val store = stores.source(key.source)?.takeIf { it.items.find(key.id) != null } ?: return null
        val type = stores.typeOf(key.source)
        val clusters = works.ofKeys(type, listOf(key))
        texts.encodeOwn(clusters.members(key))
        val members = values.membersRead(type, clusters.members(key), null)
        val read = ReadWork(clusters.members(key), members.chances)
        val predicted = scoring.scoreItem(key, read)[key]
        val model = explanations.details(key, read)
        val matches = ItemMatches(stores, type, key)
        return ItemPrediction(
            prediction = predicted?.let { Prediction(it.score) },
            interestChance = predicted?.interest,
            explanation = model.explanation.map { it.toApi() },
            reviews = reviewsShown(store, key, model),
            pictures = picturesShown(store, key, model, plugins.imageEncoder()?.id),
            parts = partsShown(store, key, model),
            pictureMatches = matches.pictures(model.pictureMatches),
            reviewMatches = matches.reviews(model.reviewMatches),
        )
    }
}
