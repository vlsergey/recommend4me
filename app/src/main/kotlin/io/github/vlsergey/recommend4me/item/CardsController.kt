package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.CardsApi
import io.github.vlsergey.recommend4me.api.model.CardFacets
import io.github.vlsergey.recommend4me.api.model.ItemRefs
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE CARDS OF THE LIST FILLED: a page of the list comes as its index holds its cards ([ItemsController.listItems]),
 * and the interface reads apart, of those it does not show already, what their sites' databases say and their facets —
 * the two at once (owner, 2026-11-30: "the UI requests the sites' data itself after the backend returned something of
 * the search").
 */
@RestController
class CardsController(private val stores: Stores, private val cards: ItemCards) : CardsApi {

    override fun readItemCards(type: String, itemRefs: ItemRefs): ResponseEntity<List<ItemSummary>> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        return ResponseEntity.ok(cards.ofSites(store, keysOf(itemRefs)))
    }

    override fun readItemFacets(type: String, itemRefs: ItemRefs): ResponseEntity<List<CardFacets>> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        val keys = keysOf(itemRefs)
        val facets = cards.facetsOf(store, keys)
        return ResponseEntity.ok(keys.mapNotNull { k -> facets[k]?.let { CardFacets(k.source, k.id, it) } })
    }

    /** The works asked for, each once, in their order. */
    private fun keysOf(refs: ItemRefs) = refs.items.map { ItemKey(it.source, it.item) }.distinct()
}
