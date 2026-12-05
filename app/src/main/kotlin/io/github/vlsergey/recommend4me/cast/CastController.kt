package io.github.vlsergey.recommend4me.cast

import io.github.vlsergey.recommend4me.api.CastsApi
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE CHOICE OF THE WAY A FACET READS THE SITE'S LINE OF CHARACTERS AND PAIRINGS, on the page of the models: the way
 * kept for the facet of the source ([CastReading.setting]), and the facet's model fitted from scratch with it in the
 * background ([FacetSuggestions.searchAnew]).
 */
@RestController
class CastController(
    private val stores: Stores,
    private val plugins: Plugins,
    private val settings: Settings,
    private val reading: CastReading,
    private val suggestions: FacetSuggestions,
) : CastsApi {
    override fun chooseFacetCast(
        type: String,
        source: String,
        facet: String,
        methodChoice: MethodChoice,
    ): ResponseEntity<Unit> {
        val store =
            stores.type(type)?.sources?.firstOrNull { it.id == source }
                ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source of $type")
        // A facet of the source that reads the line, a way installed
        val def = suggestions.facetsOf(store).firstOrNull { it.key == facet }
        if (def == null || !reading.reads(store, def)) {
            throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "$source reads no line for $facet", "field" to facet)
        }
        if (plugins.castReaders.none { it.id == methodChoice.method }) {
            throw Refusal.NO_SCORER.refuse(
                HttpStatus.NOT_FOUND,
                "No reader of a line ${methodChoice.method}",
                "scorer" to methodChoice.method,
            )
        }
        settings.set(CastReading.setting(store.id, facet), methodChoice.method)
        suggestions.searchAnew(store, facet)
        return ResponseEntity.noContent().build()
    }
}
