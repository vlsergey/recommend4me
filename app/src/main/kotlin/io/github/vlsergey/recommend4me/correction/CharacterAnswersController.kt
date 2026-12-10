package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.CharacterAnswersApi
import io.github.vlsergey.recommend4me.api.model.CharacterAnswer
import io.github.vlsergey.recommend4me.api.model.FacetAnswer
import io.github.vlsergey.recommend4me.api.model.PairingAnswer
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKind
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE USER'S ANSWERS ON THE CHARACTERS AND THE PAIRINGS OF A WORK, by the numbers of the normalized characters (owner,
 * 2026-12-10: "everything in the API and in the models to the ids of the characters"): a character is no word, and the
 * answer on a field of any value refuses them ([CorrectionsController.correctFacet]). Written as any answer is, and
 * nothing else: what the answers now make of the fields of the characters ([AnsweredFacets]).
 */
@RestController
class CharacterAnswersController(
    private val stores: Stores,
    private val indexes: ListIndexes,
    private val answering: Answering,
) : CharacterAnswersApi {

    /** The answer on a character of the work: the character by its number, or the one of a name. */
    override fun answerCharacter(
        source: String,
        item: Long,
        characterAnswer: CharacterAnswer,
    ): ResponseEntity<FacetAnswer> {
        val a = characterAnswer
        val store = storeOf(source, item, a.facet, ValueKind.CHARACTER)
        val name = a.name?.trim()?.takeIf { it.isNotEmpty() }
        val character =
            a.character?.let(ValueKey::Character)?.also { answering.refuseNoValue(store, it) }
                ?: name?.let { ValueKey.Character(ofName(store, a.facet, it)) }
                ?: throw Refusal.NO_VALUE.refuse(HttpStatus.BAD_REQUEST, "Neither a character nor a name given")
        val touched = listOfNotNull(a.facet, UniverseFacet.otherCharacters(a.facet))
        answering.answered(store, item, touched) {
            answering.writeNormative(store, item, a.facet, character, a.added)
        }
        return ResponseEntity.ok(FacetAnswer(a.facet, character.text, AnsweredFacets.of(store, item, a.facet), name))
    }

    override fun unanswerCharacter(
        source: String,
        item: Long,
        facet: String,
        character: Long,
    ): ResponseEntity<FacetAnswer> {
        val store = storeOf(source, item, facet, ValueKind.CHARACTER)
        val value = ValueKey.Character(character)
        answering.answered(store, item, listOf(facet)) { store.corrections.unsetNormative(item, facet, value) }
        return ResponseEntity.ok(FacetAnswer(facet, value.text, AnsweredFacets.of(store, item, facet)))
    }

    /** The answer on a pairing of the work, of the two characters by their numbers. */
    override fun answerPairing(source: String, item: Long, pairingAnswer: PairingAnswer): ResponseEntity<FacetAnswer> {
        val store = storeOf(source, item, PAIRINGS, ValueKind.PAIRING)
        val pairing = pairingOf(pairingAnswer.characters)
        answering.refuseNoValue(store, pairing)
        answering.answered(store, item, listOf(PAIRINGS)) {
            answering.writeNormative(store, item, PAIRINGS, pairing, pairingAnswer.added)
        }
        return ResponseEntity.ok(FacetAnswer(PAIRINGS, pairing.text, AnsweredFacets.of(store, item, PAIRINGS)))
    }

    override fun unanswerPairing(source: String, item: Long, a: Long, b: Long): ResponseEntity<FacetAnswer> {
        val store = storeOf(source, item, PAIRINGS, ValueKind.PAIRING)
        val value = ValueKey.Pairing(a, b)
        answering.answered(store, item, listOf(PAIRINGS)) { store.corrections.unsetNormative(item, PAIRINGS, value) }
        return ResponseEntity.ok(FacetAnswer(PAIRINGS, value.text, AnsweredFacets.of(store, item, PAIRINGS)))
    }

    /** The pairing of the two [characters]; refused of any other count of them. */
    private fun pairingOf(characters: List<Long>): ValueKey.Pairing {
        if (characters.size != 2)
            throw Refusal.NO_VALUE.refuse(HttpStatus.BAD_REQUEST, "A pairing is of two characters, not $characters")
        return ValueKey.Pairing(characters[0], characters[1])
    }

    /** The source of the item [item] whose [facet] is of the [kind]; refused of no such item, or of no such field. */
    private fun storeOf(source: String, item: Long, facet: String, kind: ValueKind): SourceStore {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        if (store.kinds.of(facet) != kind) throw noField(store, facet)
        return store
    }

    /**
     * The character the user names: of the dictionary, as the field's search finds it by that name; else one the user
     * named so before; else a new one of that name, the user's own.
     */
    private fun ofName(store: SourceStore, facet: String, name: String): Long {
        val type = stores.typeOf(store.id)
        val universes = type.takeIf { it.type.universes }?.universes
        val found = FacetValues.keyOf(store, universes, indexes.of(type.id), facet, name).toLongOrNull()
        return found ?: store.characterNames.namedByUser(name) ?: store.characterNames.madeUp(name, Instant.now())
    }

    private companion object {
        /** The field of the pairings. */
        const val PAIRINGS = UniverseFacets.PAIRINGS
    }
}
