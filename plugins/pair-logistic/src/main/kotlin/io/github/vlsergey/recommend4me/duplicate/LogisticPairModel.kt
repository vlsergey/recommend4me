package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.matrix.Cublas
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(LogisticPairModel::class.java)

/**
 * THE PAIRS OF WORKS BY A LOGISTIC MODEL OF THEIR LAYERS ([Logistic]), one model a kind, and their search: on the card
 * when the launch has one ([PairSearchOnCard]) — every pair of two sites compared once, scored by every model in the
 * same kernel — else in the main memory ([ProcessorSearch]).
 */
class LogisticPairModel : PairModel {
    override val id = ID

    override fun prior(): FittedPairModel = Logistic(null)

    override fun fit(pairs: List<PairLayers>, said: List<Boolean?>): FittedPairModel? = Logistic.fit(pairs, said)

    override fun unpack(bytes: ByteArray): FittedPairModel? = runCatching { Logistic.read(bytes) }.getOrNull()

    override fun search(
        search: PairSearch,
        models: List<FittedPairModel>,
        card: Cublas?,
        progress: (Double) -> Unit,
    ): List<FoundPair> {
        require(models.size <= MAX_MODELS) { "${models.size} models: a kernel scores $MAX_MODELS at most" }
        val logistic = models.map { m -> m as? Logistic ?: error("a model not of ${ID}'s making") }
        // What a pair needs to be kept, of the models as they are: told to the log, the search not yet led by it
        SearchPlan.of(search, logistic)
        val laid = logistic.map { it.laid(search.families) }
        return card?.let { PairSearchOnCard.search(search, laid, it, progress) }
            ?: ProcessorSearch.search(search, laid, Compared(search, progress))
    }

    companion object {
        const val ID = "pair-logistic"

        /** The models a search scores at once: a kernel's registers hold so many. */
        const val MAX_MODELS = 4
    }
}
