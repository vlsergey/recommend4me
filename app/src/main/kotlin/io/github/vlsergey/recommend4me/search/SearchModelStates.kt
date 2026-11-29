package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.source.TypeStore
import java.time.ZoneOffset
import org.springframework.stereotype.Component

/**
 * THE SEARCH AS THE PAGE OF THE MODELS SHOWS IT, a model as every other (owner, 2026-11-29): when it last learnt of the
 * user's judgments, how long it took, of how many lines, how the order learnt ranks the lines it never saw beside the
 * reranker's own (the mean NDCG of the first works found), whether a snippet was judged since, whether it is learning.
 */
@Component
class SearchModelStates(private val learning: SearchLearning) {

    /** The search of the [type]: of no judgment learnt yet, its state alone. */
    fun of(type: TypeStore): ModelState {
        val kept = type.searchFit.kept()
        val judged = type.searchJudgments.lastJudged()
        return ModelState(
            id = ID,
            kind = ModelState.Kind.SEARCH,
            fittedAt = kept?.fittedAt?.atOffset(ZoneOffset.UTC),
            millis = kept?.millis,
            quality = kept?.heldOut?.let { ModelQuality(ModelQuality.Measure.NDCG, it) },
            baseline = kept?.reranked?.let { ModelQuality(ModelQuality.Measure.NDCG, it) },
            settings = emptyMap(),
            items = kept?.lines,
            tried = emptyList(),
            running = learning.learning(type.id),
            stale = judged != null && (kept == null || judged > kept.fittedAt),
        )
    }

    private companion object {
        const val ID = "search"
    }
}
