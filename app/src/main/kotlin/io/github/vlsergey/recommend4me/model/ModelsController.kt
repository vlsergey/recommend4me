package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.api.ModelsApi
import io.github.vlsergey.recommend4me.api.model.FacetComparison as ApiFacetComparison
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.ModelTrial
import io.github.vlsergey.recommend4me.author.AuthorPairModelStates
import io.github.vlsergey.recommend4me.cast.CastReading
import io.github.vlsergey.recommend4me.duplicate.PairModelStates
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.search.SearchModelStates
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.FacetComparison
import io.github.vlsergey.recommend4me.suggestion.FacetComparisons
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.suggestion.SuggesterStatus
import io.github.vlsergey.recommend4me.universe.FandomLikenessStates
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE MODELS OF A CONTENT TYPE, for the page of the models: the model of the grades, the model of interest, the model
 * of every facet the application works out of every source, the models of the pairs of duplicates, and of the type that
 * keeps the universes the likeness of the fandoms' names — each with how it was last fitted, read from what is kept of
 * it.
 */
@RestController
class ModelsController(
    private val recommendations: Recommendations,
    private val suggestions: FacetSuggestions,
    private val comparisons: FacetComparisons,
    private val plugins: Plugins,
    private val stores: Stores,
    private val pairs: PairModelStates,
    private val authorPairs: AuthorPairModelStates,
    private val castReading: CastReading,
    private val fandoms: FandomLikenessStates,
    private val search: SearchModelStates,
) : ModelsApi {

    override fun listModels(type: String): ResponseEntity<List<ModelState>> {
        val typeStore = stores.type(type) ?: return ResponseEntity.notFound().build()
        val scorers = plugins.scorers.map { it.id }
        val summary = recommendations.summary(type)
        return ResponseEntity.ok(
            listOf(gradeModel(summary, scorers), interestModel(type, summary, scorers)) +
                facetModels(typeStore) +
                listOfNotNull(
                    pairs.of(typeStore),
                    authorPairs.of(typeStore),
                    fandoms.of(typeStore),
                    search.of(typeStore),
                )
        )
    }

    /** The model of the grades as it was last trained. */
    private fun gradeModel(summary: ModelSummary, scorers: List<String>): ModelState =
        summary.meta.let { meta ->
            ModelState(
                id = GRADE,
                kind = ModelState.Kind.GRADE,
                method = summary.scorer,
                methods = scorers,
                fittedAt = meta?.trainedAtMillis?.let(::time),
                millis = meta?.trainMillis,
                quality =
                    meta?.metrics?.let {
                        ModelQuality(ModelQuality.Measure.CONCORDANCE, it.concordance, it.concordanceSe)
                    },
                settings = meta?.let { mapOf(PARAMETER to it.parameter.toString()) }.orEmpty(),
                items = meta?.ratingCounts?.sum(),
                tried = meta?.candidates.orEmpty().map(::trial),
                running = summary.training,
                stale = summary.stale,
            )
        }

    /** The model of interest as it was last trained. */
    private fun interestModel(type: String, summary: ModelSummary, scorers: List<String>): ModelState =
        recommendations.interestMeta(type).let { meta ->
            ModelState(
                id = INTEREST,
                kind = ModelState.Kind.INTEREST,
                method = plugins.interestScorer(type)?.id,
                methods = scorers,
                fittedAt = meta?.trainedAtMillis?.let(::time),
                millis = meta?.trainMillis,
                quality =
                    meta?.metrics?.let { ModelQuality(ModelQuality.Measure.AUC, it.concordance, it.concordanceSe) },
                settings = meta?.let { mapOf(PARAMETER to it.parameter.toString()) }.orEmpty(),
                items = meta?.let { it.interesting + it.notInteresting },
                positives = meta?.interesting,
                tried = meta?.candidates.orEmpty().map(::trial),
                running = summary.training,
            )
        }

    /** The model of every facet the application works out of every source of the type, as it was last fitted. */
    private fun facetModels(typeStore: TypeStore): List<ModelState> {
        val methods = plugins.suggesters.map { it.id }
        val casts = plugins.castReaders.map { it.id }
        return typeStore.sources.flatMap { store ->
            val kept = store.suggestions.suggesters().associateBy(SuggesterStatus::facet)
            suggestions.facetsOf(store).map { def ->
                // The way the site's line is read: of a facet that reads it alone
                val cast = castReading.reads(store, def)
                val s = kept[def.key]
                val report = s?.fit?.report
                ModelState(
                    id = "facet:${store.id}:${def.key}",
                    kind = ModelState.Kind.FACET,
                    source = store.id,
                    facet = def.key,
                    labelKey = I18nKeys.facetLabel(store.id, def),
                    method = plugins.suggester(store.id, def.key)?.id,
                    methods = methods,
                    cast = castReading.readerOf(store.id, def.key)?.id?.takeIf { cast },
                    casts = if (cast) casts else null,
                    fittedAt = s?.fittedAt?.atOffset(ZoneOffset.UTC),
                    millis = s?.fit?.millis,
                    quality = report?.let { ModelQuality(ModelQuality.Measure.LOSS, it.loss, it.lossError) },
                    settings = report?.chosen.orEmpty(),
                    items = s?.fit?.items,
                    propertyValues = s?.fit?.values,
                    tried = report?.tried.orEmpty().map { ModelTrial(it.settings, it.loss, it.lossError, it.millis) },
                    fromScratch = report?.fromScratch,
                    running = suggestions.searching(store, def.key),
                )
            }
        }
    }

    override fun getFacetComparison(type: String, source: String, facet: String): ResponseEntity<ApiFacetComparison> {
        val comparison = stores.type(type)?.sources?.firstOrNull { it.id == source }?.let { comparisons.of(it, facet) }
        return comparison?.let { ResponseEntity.ok(it.toApi()) } ?: ResponseEntity.notFound().build()
    }

    override fun startFacetComparison(type: String, source: String, facet: String): ResponseEntity<ApiFacetComparison> {
        // A facet the source has, of a source the type has
        val store =
            stores
                .type(type)
                ?.sources
                ?.firstOrNull { it.id == source }
                ?.takeIf { s ->
                    suggestions.facetsOf(s).any { it.key == facet }
                }
        return if (store == null) ResponseEntity.notFound().build()
        else ResponseEntity.ok(comparisons.start(store, facet).toApi())
    }

    override fun chooseFacetMethod(
        type: String,
        source: String,
        facet: String,
        methodChoice: MethodChoice,
    ): ResponseEntity<Unit> {
        val store =
            stores.type(type)?.sources?.firstOrNull { it.id == source } ?: return ResponseEntity.notFound().build()
        return if (suggestions.chooseMethod(store, facet, methodChoice.method)) ResponseEntity.noContent().build()
        else ResponseEntity.notFound().build()
    }

    private fun FacetComparison.toApi() =
        ApiFacetComparison(
            startedAt = startedAt.atOffset(ZoneOffset.UTC),
            finishedAt = finishedAt?.atOffset(ZoneOffset.UTC),
            items = items,
            methods =
                methods.map { m ->
                    MethodQuality(
                        method = m.method,
                        state = MethodQuality.State.valueOf(m.state.name),
                        error = m.error,
                        millis = m.millis,
                        quality = m.report?.let { ModelQuality(ModelQuality.Measure.LOSS, it.loss, it.lossError) },
                        settings = m.report?.chosen.orEmpty(),
                    )
                },
        )

    override fun searchFacetModel(type: String, source: String, facet: String): ResponseEntity<Unit> {
        val store =
            stores.type(type)?.sources?.firstOrNull { it.id == source } ?: return ResponseEntity.notFound().build()
        return if (suggestions.searchAnew(store, facet)) ResponseEntity.noContent().build()
        else ResponseEntity.notFound().build()
    }

    private fun trial(r: RankingResult) =
        ModelTrial(mapOf(PARAMETER to r.parameter.toString()), r.metrics.concordance, r.metrics.concordanceSe)

    private fun time(millis: Long) = Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC)

    private companion object {
        const val GRADE = "grade"
        const val INTEREST = "interest"

        /** The name the scorer's one parameter is shown by. */
        const val PARAMETER = "parameter"
    }
}
