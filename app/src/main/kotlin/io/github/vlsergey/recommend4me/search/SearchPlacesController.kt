package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.api.SearchPlacesApi
import io.github.vlsergey.recommend4me.api.model.SearchPlaceFound
import io.github.vlsergey.recommend4me.api.model.SearchPlacesAsked
import io.github.vlsergey.recommend4me.item.ItemCards
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * WHERE THE LINE IS SAID IN THE WORKS A SEARCH SHOWS: asked by the interface once a page of a search is shown, of every
 * work shown by the passage nearest by meaning, found now, the works asked together ([SearchPlaces]).
 */
@RestController
class SearchPlacesController(
    private val stores: Stores,
    private val search: Search,
    private val places: SearchPlaces,
) : SearchPlacesApi {

    override fun findSearchPlaces(
        type: String,
        searchPlacesAsked: SearchPlacesAsked,
    ): ResponseEntity<List<SearchPlaceFound>> {
        stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        val shown = searchPlacesAsked.shown.map { ShownPassage(ItemKey(it.source, it.item), it.field, it.text) }
        val found = places.of(type, searchPlacesAsked.query, shown)
        val where = search.places(found)
        return ResponseEntity.ok(
            found.map { (key, match) ->
                SearchPlaceFound(key.source, key.id, ItemCards.searchMatch(match, where.getValue(key)))
            }
        )
    }
}
