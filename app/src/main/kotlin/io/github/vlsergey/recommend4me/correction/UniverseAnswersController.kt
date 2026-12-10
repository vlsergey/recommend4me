package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.UniverseAnswersApi
import io.github.vlsergey.recommend4me.api.model.FacetAnswer
import io.github.vlsergey.recommend4me.api.model.UniverseAnswer
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKind
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE USER'S ANSWERS ON THE UNIVERSES OF A WORK, the universes named by the numbers of their normalized fandoms (owner,
 * 2026-12-10: "the universes are numbers, normative"): a universe is no word, and the answer on a field of any value
 * refuses the universes ([CorrectionsController.correctFacet]). Written as any answer is, and nothing else: what the
 * answers now make of the field of the universes ([AnsweredFacets]).
 */
@RestController
class UniverseAnswersController(
    private val stores: Stores,
    private val indexes: ListIndexes,
    private val answering: Answering,
) : UniverseAnswersApi {

    /** The answer on a universe of the work: the universe by its number, or the one of a name of the dictionary. */
    override fun answerUniverse(
        source: String,
        item: Long,
        universeAnswer: UniverseAnswer,
    ): ResponseEntity<FacetAnswer> {
        val store = storeOf(source, item)
        val a = universeAnswer
        val name = a.name?.trim()?.takeIf { it.isNotEmpty() }
        val universe =
            a.universe?.let(ValueKey::Universe)?.also { answering.refuseNoValue(store, it) }
                ?: name?.let { ofName(store, it) }
                ?: throw Refusal.NO_VALUE.refuse(HttpStatus.BAD_REQUEST, "Neither a universe nor a name given")
        answering.answered(store, item, listOf(FACET)) {
            answering.writeNormative(store, item, FACET, universe, a.added)
        }
        return ResponseEntity.ok(FacetAnswer(FACET, universe.text, AnsweredFacets.of(store, item, FACET), name))
    }

    override fun unanswerUniverse(source: String, item: Long, universe: Long): ResponseEntity<FacetAnswer> {
        val store = storeOf(source, item)
        val value = ValueKey.Universe(universe)
        answering.answered(store, item, listOf(FACET)) { store.corrections.unsetNormative(item, FACET, value) }
        return ResponseEntity.ok(FacetAnswer(FACET, value.text, AnsweredFacets.of(store, item, FACET)))
    }

    /** The source of the item [item] whose works have universes; refused of no such item, or of a source of none. */
    private fun storeOf(source: String, item: Long): SourceStore {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        if (store.kinds.of(FACET) != ValueKind.UNIVERSE) throw noField(store, FACET)
        return store
    }

    /** The universe of the dictionary the user names, as the field's search finds it; refused of a name of none. */
    private fun ofName(store: SourceStore, name: String): ValueKey {
        val type = stores.typeOf(store.id)
        val universes = type.takeIf { it.type.universes }?.universes
        val key = FacetValues.keyOf(store, universes, indexes.of(type.id), FACET, name)
        return FandomRepository.idOf(key)?.let(ValueKey::Universe)
            ?: throw Refusal.NOT_IN_DICTIONARY.refuse(
                HttpStatus.BAD_REQUEST,
                "'$name' is no universe of the dictionary",
                "value" to name,
            )
    }

    private companion object {
        /** The field of the universes. */
        const val FACET = UniverseFacet.KEY
    }
}
