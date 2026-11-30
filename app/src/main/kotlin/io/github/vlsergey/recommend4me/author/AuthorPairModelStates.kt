package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.source.TypeStore
import java.time.ZoneOffset
import org.springframework.stereotype.Component

/**
 * THE MODEL OF THE AUTHORS' PAIRS AS THE PAGE OF THE MODELS SHOWS IT: the scorer it is fitted by — one of those the
 * works' pairs, the grades and interest are —, when the last search of the authors' duplicates fitted it and how long
 * it took, the concordance of the pairs held out, the pairs it learnt are one person and told apart, as the search kept
 * them; being fitted while a search is planned or running; stale when the scorer chosen is not the one that made it.
 */
@Component
class AuthorPairModelStates(private val models: PairModels, private val search: AuthorSearch) {
    /** The model of the authors' pairs of the [type]; none of a type with no authors' search. */
    fun of(type: TypeStore): ModelState? {
        if (type.sources.none { authorFacetOf(it) != null }) return null
        val made = type.authorCandidates.search()
        val fit = made?.fit
        val method = models.authorScorer(type.id)?.id
        return ModelState(
            id = ID,
            kind = ModelState.Kind.AUTHOR_PAIRS,
            method = method,
            methods = models.scorerIds(),
            fittedAt = fit?.let { made.madeAt.atOffset(ZoneOffset.UTC) },
            millis = fit?.millis,
            quality = fit?.concordance?.let { ModelQuality(ModelQuality.Measure.CONCORDANCE, it, fit.concordanceSe) },
            settings = emptyMap(),
            items = fit?.let { it.same + it.different },
            answers = fit?.let { mapOf(SAME to it.same, DIFFERENT to it.different) },
            tried = emptyList(),
            running = search.isSearching(type),
            stale = fit != null && fit.model != method,
        )
    }

    private companion object {
        const val ID = "authorPairs"
        const val SAME = "SAME"
        const val DIFFERENT = "DIFFERENT"
    }
}
