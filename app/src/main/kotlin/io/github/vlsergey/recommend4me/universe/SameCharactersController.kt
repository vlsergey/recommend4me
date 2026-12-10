package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.SameCharactersApi
import io.github.vlsergey.recommend4me.api.model.CharacterOriginal
import io.github.vlsergey.recommend4me.api.model.SameCharacter
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * ONE CHARACTER IN SEVERAL ENTRIES OF A CATALOGUE, AS THE USER SAYS: of a pair of one character (#158) which of the two
 * is the character, or that they are two; of a version of a character whether it is one with its original — each over
 * the catalogue's word, and taken back to it ([CharacterSameness]).
 */
@RestController
class SameCharactersController(private val universes: Universes) : SameCharactersApi {

    override fun chooseSameCharacter(
        catalogue: String,
        universe: String,
        character: String,
        sameCharacter: SameCharacter,
    ): ResponseEntity<Unit> = chosen { universes.chooseSame(catalogue, universe, character, sameCharacter.main) }

    override fun resetSameCharacter(catalogue: String, universe: String, character: String): ResponseEntity<Unit> =
        chosen {
            universes.resetSame(catalogue, universe, character)
        }

    override fun chooseCharacterOriginal(
        catalogue: String,
        universe: String,
        character: String,
        characterOriginal: CharacterOriginal,
    ): ResponseEntity<Unit> = chosen { universes.chooseOriginal(catalogue, universe, character, characterOriginal.one) }

    override fun resetCharacterOriginal(catalogue: String, universe: String, character: String): ResponseEntity<Unit> =
        chosen {
            universes.chooseOriginal(catalogue, universe, character, null)
        }
}
