package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.source.TypeStore
import java.time.ZoneOffset
import org.springframework.stereotype.Component

/**
 * THE MODELS OF THE PAIRS AS THE PAGE OF THE MODELS SHOWS THEM: the scorer the chances are told by — one of those the
 * grades and interest are learnt by —, when they were last fitted and how long it took, the concordance of the pairs of
 * one work held out, the answers they learnt from by the word, as the fitting kept them — never every word on every
 * pair read to count them; being fitted while a search or a fitting is planned or running; stale when the scorer chosen
 * is not the one that made them.
 */
@Component
class PairModelStates(
    private val models: PairModels,
    private val duplicates: Duplicates,
    private val fitting: PairFitting,
) {
    /** The models of the pairs of the [type]; none of a type of one site, which has no pairs. */
    fun of(type: TypeStore): ModelState? {
        if (type.sources.size < 2) return null
        val search = type.duplicates.search()
        val learnt = search?.fitAnswers.orEmpty()
        val method = models.workScorer(type.id)?.id
        val told = search?.toldScorer?.let { id -> search.toldSame?.let { models.unpack(id, it) } }
        return ModelState(
            id = ID,
            kind = ModelState.Kind.PAIRS,
            method = method,
            methods = models.scorerIds(),
            quality =
                told?.meta?.let { ModelQuality(ModelQuality.Measure.CONCORDANCE, it.concordance, it.concordanceSe) },
            fittedAt = search?.fittedAt?.atOffset(ZoneOffset.UTC),
            millis = search?.fitMillis,
            settings = emptyMap(),
            items = learnt.values.sum(),
            answers = learnt,
            tried = emptyList(),
            running = duplicates.isSearching(type) || fitting.isFitting(type),
            stale = search?.toldScorer != null && search.toldScorer != method,
        )
    }

    private companion object {
        const val ID = "pairs"
    }
}
