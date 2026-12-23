package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.draft.DictionaryInputs
import io.github.vlsergey.recommend4me.model.FieldChanges
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import java.time.Instant

/**
 * The fields due at the start of a source's pass. Check dates before loading any answers or models. A changed output
 * also reaches the rest of the chain after a manual fit or an interrupted pass.
 */
internal class FacetRefresh
private constructor(
    val store: SourceStore,
    val inputsAt: Instant,
    val fields: List<Field>,
    val counted: Int,
    val unreported: Boolean,
) {
    class Field(val facet: FacetDef, val suggester: FacetSuggester?, val due: Boolean)

    companion object {
        fun of(
            store: SourceStore,
            facets: List<FacetDef>,
            plugins: Plugins,
            inputsAt: Instant,
            dictionaries: DictionaryInputs,
            source: FieldChanges?,
        ): FacetRefresh? {
            val waiting = source?.waiting == true
            val dates = facets.associateWith { dictionaries.changedAt(store.kinds.of(it.key)) }
            fun pending(at: Instant?) = at != null && (source?.fittedAt == null || source.fittedAt < at)
            if (!waiting && dates.values.none(::pending)) return null
            val models = store.facetDates.of(facets.map { it.key })
            var preceding: Instant? = null
            val fields = facets.map { facet ->
                val model = models[facet.key]
                val suggester = plugins.suggester(store.id, facet.key)
                val dictionary = dates[facet]
                val due =
                    when {
                        suggester == null -> false
                        model == null -> waiting || pending(dictionary)
                        else -> !model.current(suggester.id, source?.worksAt, dictionary, preceding)
                    }
                preceding = listOfNotNull(preceding, model?.outputAt).maxOrNull()
                Field(facet, suggester, due)
            }
            // A dictionary edit or a single answer does not consume changes still below the site's threshold.
            val counted = if (source != null && pending(source.worksAt)) source.counted else 0
            val unreported = models.values.any { it.unreportedSince(source?.fittedAt) }
            return FacetRefresh(store, inputsAt, fields, counted, unreported)
        }
    }
}
