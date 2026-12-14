package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.api.ModelsApi
import io.github.vlsergey.recommend4me.api.model.FacetComparison as ApiFacetComparison
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.ModelTrial
import io.github.vlsergey.recommend4me.author.AuthorPairModelStates
import io.github.vlsergey.recommend4me.cast.CastReading
import io.github.vlsergey.recommend4me.duplicate.PairModelStates
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.search.SearchModelStates
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.FacetComparisons
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.suggestion.SuggesterStatus
import io.github.vlsergey.recommend4me.universe.FandomLikenessStates
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.HttpStatus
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
        val typeStore = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        val scorers = plugins.scorers.map { it.id }
        val summary = recommendations.summary(type)
        // The changes of no word of the user's the models of the grades and of interest count, one count of both
        val graded = typeStore.autoChanges.of(ModelAutoChanges.GRADES)
        return ResponseEntity.ok(
            listOf(gradeModel(summary, scorers, graded), interestModel(type, summary, scorers, graded)) +
                facetModels(typeStore) +
                listOfNotNull(
                    pairs.of(typeStore),
                    authorPairs.of(typeStore),
                    fandoms.of(typeStore),
                    search.of(typeStore),
                )
        )
    }

    /** The model of the grades as it was last trained, and the changes [counted] beside it. */
    private fun gradeModel(summary: ModelSummary, scorers: List<String>, counted: AutoChangesCounted?): ModelState =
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
                autoChanges = counted?.changes ?: 0,
                autoChangesDue = ModelAutoChanges.due(counted?.learnt),
            )
        }

    /** The model of interest as it was last trained, and the changes [counted] beside it. */
    private fun interestModel(
        type: String,
        summary: ModelSummary,
        scorers: List<String>,
        counted: AutoChangesCounted?,
    ): ModelState =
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
                items = meta?.levels?.values?.sum(),
                answers = meta?.levels.orEmpty().mapKeys { it.key.toString() },
                tried = meta?.candidates.orEmpty().map(::trial),
                running = summary.training,
                autoChanges = counted?.changes ?: 0,
                autoChangesDue = ModelAutoChanges.due(counted?.learnt),
            )
        }

    /** The model of every facet the application works out of every source of the type, as it was last fitted. */
    private fun facetModels(typeStore: TypeStore): List<ModelState> {
        val methods = plugins.suggesters.map { it.id }
        val casts = plugins.castReaders.map { it.id }
        val changes = typeStore.autoChanges
        return typeStore.sources.flatMap { store ->
            val kept = store.suggestions.suggesters().associateBy(SuggesterStatus::facet)
            // The changes of no word of the user's the models of the source's fields count, one count of them all
            val counted = changes.of(ModelAutoChanges.fields(store.id))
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
                    autoChanges = counted?.changes ?: 0,
                    autoChangesDue = ModelAutoChanges.due(counted?.learnt),
                )
            }
        }
    }

    override fun getFacetComparison(type: String, source: String, facet: String): ResponseEntity<ApiFacetComparison> {
        return comparisons.of(facetOf(type, source, facet), facet)?.let { ResponseEntity.ok(it) }
            ?: ResponseEntity.noContent().build()
    }

    override fun startFacetComparison(type: String, source: String, facet: String): ResponseEntity<ApiFacetComparison> {
        // A facet the source has, of a source the type has
        val store = facetOf(type, source, facet)
        return ResponseEntity.ok(comparisons.start(store, facet))
    }

    override fun chooseFacetMethod(
        type: String,
        source: String,
        facet: String,
        methodChoice: MethodChoice,
    ): ResponseEntity<Unit> {
        val store = facetOf(type, source, facet)
        if (!suggestions.chooseMethod(store, facet, methodChoice.method)) {
            throw Refusal.NO_SCORER.refuse(
                HttpStatus.NOT_FOUND,
                "No suggester ${methodChoice.method}",
                "scorer" to methodChoice.method,
            )
        }
        return ResponseEntity.noContent().build()
    }

    override fun searchFacetModel(type: String, source: String, facet: String): ResponseEntity<Unit> {
        suggestions.searchAnew(facetOf(type, source, facet), facet)
        return ResponseEntity.noContent().build()
    }

    /** The source [source] of the [type] with its suggested [facet]; refused when there is no such source or facet. */
    private fun facetOf(type: String, source: String, facet: String): SourceStore {
        val store =
            stores.type(type)?.sources?.firstOrNull { it.id == source }
                ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source of $type")
        if (suggestions.facetsOf(store).none { it.key == facet })
            throw Refusal.NO_FIELD.refuse(
                HttpStatus.NOT_FOUND,
                "No suggested field $facet of $source",
                "field" to facet,
            )
        return store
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
