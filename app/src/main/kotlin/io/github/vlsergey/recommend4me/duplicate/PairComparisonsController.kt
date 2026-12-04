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
        stores.type(type)?.let { comparisons.of(it, authors = false) }?.let { ResponseEntity.ok(it) }
            ?: ResponseEntity.notFound().build()

    override fun startPairComparison(type: String): ResponseEntity<ApiPairComparison> =
        stores.type(type)?.let { ResponseEntity.ok(comparisons.startOfWorks(it)) } ?: ResponseEntity.notFound().build()
}
