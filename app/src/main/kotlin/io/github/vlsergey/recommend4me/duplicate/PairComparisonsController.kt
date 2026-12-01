package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.PairComparisonsApi
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.manner.MannerPairs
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
                val said = answered.associate { (c, word) -> c.pair to word }
                val learning = PairModels.learning(answered.map { it.first }, said).first
                // The pairs of one work's model in its order, with the manners of their two works (an experiment)
                val pairs =
                    answered
                        .map { it.first.pair }
                        .filter {
                            said.getValue(it).let { a ->
                                a != DuplicateAnswer.TRANSLATION && a != DuplicateAnswer.PARTIAL
                            }
                        }
                val manners = MannerPairs.ofWorks(store, LanguageSnapshot.current(store), pairs)
                mapOf("" to learning, PairComparisons.WITH_MANNERS to MannerPairs.with(learning, manners))
            }
        return ResponseEntity.ok(started.toApi())
    }
}
