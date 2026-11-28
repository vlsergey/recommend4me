package io.github.vlsergey.recommend4me.layer

import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(LayerCorrections::class.java)

/**
 * THE USER CORRECTS THE APPLICATION'S LAYER, NOT THE SITE. Corrections made of a site's facet before the layer had its
 * own — a site's tag confirmed or taken away — are the user's word of the layer's facet learnt from that one
 * ([FacetDef.examplesFrom][io.github.vlsergey.recommend4me.source.FacetDef.examplesFrom]): moved there on start, to the
 * normalized tag the site's tag is bound to. Any other correction of a site's facet is left as it is and named in the
 * log, for the user to decide on: no new one can be made.
 */
@Component
class LayerCorrections(private val stores: Stores) {

    @Order(2)
    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        stores.sources.forEach { s ->
            val layerOf =
                s.schema.facets.filter { it.editable && it.examplesFrom != null }.associateBy { it.examplesFrom!! }
            // The answers of the facets not answered on any more alone, by the index of the facets: not every answer
            val stale = s.corrections.onValues.facetsOutside(s.schema.facets.filter { it.editable }.map { it.key })
            if (stale.isEmpty()) return@forEach
            val now = Instant.now()
            var moved = 0
            stale
                .groupBy { it.facet }
                .forEach { (facet, list) ->
                    val layer = layerOf[facet]
                    if (layer == null) {
                        log.warn(
                            "{}: {} corrections of the site's facet {}, which is not corrected any more: {}",
                            s.id,
                            list.size,
                            facet,
                            list.joinToString { "${it.itemId}:${if (it.added) "+" else "-"}${it.key}" },
                        )
                        return@forEach
                    }
                    val keys = list.map { it.key }
                    val names = s.names(facet, keys)
                    val bound = s.tags.bindingsOf(s.id, keys)
                    list.forEach { c ->
                        val name = names[c.key] ?: c.name ?: c.key
                        // The normalized tag the site's tag is bound to; one the user made up, a new normalized tag of
                        // its name
                        val id = bound[c.key] ?: s.tags.create(name.trim())
                        s.corrections.setFacet(c.itemId, layer.key, TagRepository.key(id), c.added, name.trim(), now)
                        s.corrections.unsetFacet(c.itemId, facet, c.key)
                        moved++
                    }
                }
            if (moved > 0) log.info("{}: {} corrections of the site's values moved to the layer's", s.id, moved)
        }
    }
}
