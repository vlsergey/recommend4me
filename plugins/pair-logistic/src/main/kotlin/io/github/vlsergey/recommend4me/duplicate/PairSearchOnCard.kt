package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.NoCardRoom
import io.github.vlsergey.recommend4me.matrix.OnCard
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(PairSearchOnCard::class.java)

/**
 * THE SEARCH OF THE PAIRS ON THE CARD ([LogisticPairModel.search] of a launch that has one): every work's nearest by a
 * graph ([GraphSearch]) when the card holds every work at once, else every pair of two sites compared by tiles
 * ([CardSearch]); null when the card fails it, the search then the processor's ([ProcessorSearch]).
 */
@OnCard
internal object PairSearchOnCard {
    /**
     * The search on the card: of every work its nearest by a graph; every pair of works of trigrams of other widths.
     * Null when the card fails it: the search is the processor's.
     */
    fun search(
        search: PairSearch,
        laid: List<Logistic.Laid>,
        card: Cublas,
        progress: (Double) -> Unit,
    ): List<FoundPair>? {
        val started = System.currentTimeMillis()
        return runCatching {
            graph(search, laid, card)?.found()
                ?: Compared(search, progress).let { compared ->
                    CardSearch.search(search, laid, card, compared = compared).also {
                        compared.told()
                        log.info("pairs searched on the card in {} ms", System.currentTimeMillis() - started)
                    }
                }
        }
            .onFailure { e ->
                log.warn(
                    "the pairs were not searched on the card ({}): in the main memory",
                    e.message ?: e.javaClass.simpleName,
                )
            }
            .getOrNull()
    }

    /** The search by the graph; none when the card has no room for every work at once: the tiles' then. */
    private fun graph(search: PairSearch, laid: List<Logistic.Laid>, card: Cublas): Likeliest? =
        try {
            GraphSearch.search(search, laid, card)
        } catch (_: NoCardRoom) {
            log.info("the graph has no room on the card: every pair searched by tiles")
            null
        }
}
