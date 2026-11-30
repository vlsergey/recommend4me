package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.PairComparisonsApi
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * The plugins of pairs compared on the works' duplicates, on the page of the models ([PairComparisons]); those of the
 * authors' are compared by the authors' own requests.
 */
@RestController
class PairComparisonsController(private val stores: Stores, private val comparisons: PairComparisons) :
    PairComparisonsApi {

    override fun getPairComparison(type: String): ResponseEntity<ApiPairComparison> =
        stores.type(type)?.let { comparisons.ofWorks(it) }?.let { ResponseEntity.ok(it.toApi()) }
            ?: ResponseEntity.notFound().build()

    /** The plugins of pairs compared on what the model of one work learns of: the pairs answered, as they are kept. */
    override fun startPairComparison(type: String): ResponseEntity<ApiPairComparison> {
        val store = stores.type(type) ?: return ResponseEntity.notFound().build()
        val started =
            comparisons.startOfWorks(store) {
                val answered = store.duplicates.reads.answered()
                PairModels.learning(answered.map { it.first }, answered.associate { (c, word) -> c.pair to word }).first
            }
        return ResponseEntity.ok(started.toApi())
    }
}
