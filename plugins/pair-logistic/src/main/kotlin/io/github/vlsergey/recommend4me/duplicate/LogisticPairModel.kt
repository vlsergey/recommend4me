package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.matrix.Cublas
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(LogisticPairModel::class.java)

/**
 * THE PAIRS BY A LOGISTIC MODEL OF THEIR FEATURES ([Logistic]), one model a kind — of works, of authors —, and the
 * search of the pairs of works: on the card when the launch has one ([PairSearchOnCard]) — every pair of two sites
 * compared once, scored by every model in the same kernel — else in the main memory ([ProcessorSearch]).
 */
class LogisticPairModel : PairModel {
    override val id = ID

    override fun prior(): FittedPairModel = Logistic(null)

    override fun fit(layout: PairLayout, pairs: List<PairFeatures>, said: List<Boolean?>): FittedPairModel? =
        Logistic.fit(layout, pairs, said)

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
            ?: Compared(search, progress).let { compared ->
                ProcessorSearch.search(search, laid, compared).also { compared.told() }
            }
    }

    companion object {
        const val ID = "pair-logistic"

        /** The models a search scores at once: a kernel's registers hold so many. */
        const val MAX_MODELS = 4
    }
}
