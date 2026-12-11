package io.github.vlsergey.recommend4me.source

import io.github.vlsergey.recommend4me.contenttype.ContentType
import io.github.vlsergey.recommend4me.contenttype.StandardFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacetDefs

/**
 * WHAT THE APPLICATION KNOWS OF A SOURCE'S ITEMS ([SourceStore.schema]): the source's own schema — the site's word,
 * never corrected — and the application's layer over it, which the user corrects: the universe of fan fiction, the
 * standard facets of the content type worked out for every work. Made of the plugins alone, as the stores are and as a
 * migration reads the sources before them ([io.github.vlsergey.recommend4me.database.Databases]).
 */
object LayeredSchema {
    /** The schema of the [source] of the [contentType] with the application's layer over it. */
    fun of(source: Source, contentType: ContentType): SourceSchema {
        val layer =
            (if (contentType.universes) UniverseFacetDefs.defs(source.schema) else emptyList()) +
                contentType.layer.map { standard ->
                    fun keyOf(of: StandardFacet?) = of?.let { o ->
                        source.schema.facets.firstOrNull { it.standard === o }?.key
                    }
                    val examples = keyOf(standard.examples)
                    standard.asLayerFacet(examplesFrom = examples, originalFacet = examples ?: keyOf(standard.original))
                }
        val parts = source.schema.facets.any { it.partOf != null }
        return if (layer.isEmpty() && !parts) source.schema
        else
            SourceSchema(
                // A facet of the plugin's that is a part of another is none of the application's ([facetParts])
                facets = source.schema.facets.filter { it.partOf == null } + layer,
                numbers = source.schema.numbers,
                texts = source.schema.texts,
                reviews = source.schema.reviews,
                parts = source.schema.parts,
                versioned = source.schema.versioned,
                universeLine = source.schema.universeLine,
                kindFrom = source.schema.kindFrom,
                picturesTell = source.schema.picturesTell,
            )
    }
}
