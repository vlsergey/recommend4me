package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.PairComparisonsApi
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.refusal.Refusal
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
        comparisons.of(stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type"), authors = false)?.let {
            ResponseEntity.ok(it)
        } ?: ResponseEntity.noContent().build()

    override fun startPairComparison(type: String): ResponseEntity<ApiPairComparison> =
        ResponseEntity.ok(comparisons.startOfWorks(stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")))
}
