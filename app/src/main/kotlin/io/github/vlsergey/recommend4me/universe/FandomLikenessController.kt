package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.FandomLikenessApi
import io.github.vlsergey.recommend4me.api.model.FandomWayComparison as ApiFandomWayComparison
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.refusal.Refusal
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE LIKENESS OF THE FANDOMS' NAMES ASKED FOR ON THE PAGE OF THE MODELS, of the type that keeps the universes: learnt
 * again, the ways a site's fandom is read compared, one of them chosen.
 */
@RestController
class FandomLikenessController(
    private val states: FandomLikenessStates,
    private val learning: FandomLikenessLearning,
    private val comparisons: FandomWayComparisons,
    private val ways: FandomWays,
) : FandomLikenessApi {

    override fun fitFandomLikeness(type: String): ResponseEntity<Unit> {
        states.keeper(type) ?: Refusal.NO_UNIVERSES.notFound("No type $type has universes")
        learning.asked()
        return ResponseEntity.noContent().build()
    }

    override fun getFandomWayComparison(type: String): ResponseEntity<ApiFandomWayComparison> {
        states.keeper(type) ?: Refusal.NO_UNIVERSES.notFound("No type $type has universes")
        return comparisons.last()?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()
    }

    override fun startFandomWayComparison(type: String): ResponseEntity<ApiFandomWayComparison> {
        states.keeper(type) ?: Refusal.NO_UNIVERSES.notFound("No type $type has universes")
        return comparisons.start()?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_UNIVERSES.notFound("No type $type has universes")
    }

    override fun chooseFandomWay(type: String, methodChoice: MethodChoice): ResponseEntity<Unit> {
        val way = FandomWay.entries.firstOrNull { it.name == methodChoice.method }
        return when {
            states.keeper(type) == null -> Refusal.NO_UNIVERSES.notFound("No type $type has universes")
            way == null ->
                throw Refusal.NO_SCORER.refuse(
                    HttpStatus.BAD_REQUEST,
                    "No way of the fandoms ${methodChoice.method}",
                    "scorer" to methodChoice.method,
                )
            else -> {
                ways.choose(way)
                ResponseEntity.noContent().build()
            }
        }
    }
}
