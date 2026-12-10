package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.api.CharacterRelationsApi
import io.github.vlsergey.recommend4me.api.model.CharacterMerge
import io.github.vlsergey.recommend4me.api.model.CharacterMergePreview
import io.github.vlsergey.recommend4me.api.model.CharacterRef
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.withUniverses
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * TWO CHARACTERS MADE ONE, OR TWO AGAIN, AS THE USER OR AN AI AGENT SAYS ([CharacterRelations]): what a merge would do,
 * the merge, the parting — by the characters' numbers.
 */
@RestController
class CharacterRelationsController(private val relations: CharacterRelations, private val stores: Stores) :
    CharacterRelationsApi {

    override fun previewCharacterMerge(character: Long, main: Long): ResponseEntity<CharacterMergePreview> {
        val p = relations.preview(character, main)
        val refs = refsOf(listOfNotNull(p.character, p.main, p.asked) + p.carried)
        return ResponseEntity.ok(
            CharacterMergePreview(
                character = refs.getValue(p.character),
                main = refs.getValue(p.main),
                carried = p.carried.map(refs::getValue),
                works = p.works,
                asked = p.asked?.let(refs::getValue),
            )
        )
    }

    override fun mergeCharacter(characterMerge: CharacterMerge): ResponseEntity<CharacterRef> {
        val main = relations.merge(characterMerge.character, characterMerge.main)
        return ResponseEntity.ok(refsOf(listOf(main)).getValue(main))
    }

    override fun splitCharacter(character: Long): ResponseEntity<Unit> {
        relations.split(character)
        return ResponseEntity.noContent().build()
    }

    /**
     * The [characters] as the interface names them: by the names of the dictionary — every character has one: the
     * user's, its entry's, the one it was last listed by —, with what it says of them.
     */
    private fun refsOf(characters: List<Long>): Map<Long, CharacterRef> {
        val names = stores.withUniverses().first().universes.names
        val keys = characters.distinct().map(Long::toString)
        val named = names.characterNames(keys)
        val described = names.characterDescriptions(keys)
        return characters.associateWith { n ->
            CharacterRef(number = n, name = named.getValue(n.toString()).first, description = described[n.toString()])
        }
    }
}
