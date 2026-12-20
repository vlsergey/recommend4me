package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.model.CharacterMark as ShownMark
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey
import java.time.Instant
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

/** Characteristics of a character in this work (docs/tagging.md, section 2a). */
@Component
class CharacterMarking {
    fun markByOwner(store: SourceStore, item: Long, facet: String, character: Long, mark: String, marked: Boolean) {
        if (facet !in UniverseFacet.CHARACTER_FACETS) throw noCharacter(item, character)
        val trait = traitOf(mark)
        if (!marked) {
            store.corrections.marks.unset(item, facet, character, trait)
            return
        }
        val value = ValueKey.Character(character)
        val answer = store.corrections.facetsOf(item).firstOrNull { it.facet == facet && it.key == value }
        if (answer?.added != true) store.corrections.setNormative(item, facet, value, true, Instant.now(), null)
        store.corrections.marks.set(item, facet, character, trait, null, Instant.now())
    }

    /** Validate the whole choice first. The owner has precedence for each kind. */
    fun markByAgent(
        store: SourceStore,
        item: Long,
        character: Long,
        marks: Collection<String>,
        saidBy: String,
    ): Marked {
        val answer =
            store.corrections.facetsOf(item).firstOrNull {
                it.facet in UniverseFacet.CHARACTER_FACETS && it.key.character == character && it.added
            } ?: throw noCharacter(item, character)
        val facet = answer.facet
        val traits = marks.distinct().map(::traitOf)
        if (traits.distinctBy { it.kind }.size != traits.size) throw invalid(marks.joinToString())
        val own = store.corrections.marks.of(item).filter { it.facet == facet && it.character == character }
        val owners = own.filter { it.saidBy == null }.map { it.trait.kind }.toSet()
        own.filter { it.saidBy != null && traits.none { next -> next.kind == it.trait.kind } }
            .forEach { store.corrections.marks.unset(item, facet, character, it.trait) }
        val now = Instant.now()
        traits
            .filter { it.kind !in owners }
            .forEach {
                store.corrections.marks.set(item, facet, character, it, saidBy, now)
            }
        return Marked(facet, store.corrections.marks.of(item).filter { it.character == character })
    }

    class Marked(val facet: String, val marks: List<CharacterMark>)

    private fun traitOf(code: String) = CharacterTrait.entries.firstOrNull { it.code == code } ?: throw invalid(code)

    private fun invalid(code: String) =
        Refusal.INVALID_CHARACTER_TRAIT.refuse(HttpStatus.CONFLICT, "Invalid character trait: $code", "mark" to code)

    private fun noCharacter(item: Long, character: Long) =
        Refusal.MARK_OF_NO_CHARACTER.refuse(
            HttpStatus.CONFLICT,
            "The work of $item has not the character $character by an answer: it carries no marks",
        )

    companion object {
        fun shown(store: SourceStore, marks: List<CharacterMark>): ShownMarks {
            if (marks.isEmpty()) return ShownMarks(emptyMap(), emptySet())
            val characters = store.names(UniverseFacets.CHARACTERS, marks.map { it.character.toString() }.distinct())
            val byCharacter =
                marks.groupBy({ it.character.toString() }) {
                    ShownMark(
                        character = it.character,
                        characterName = characters[it.character.toString()] ?: it.character.toString(),
                        mark = it.trait.code,
                        saidBy = it.saidBy,
                    )
                }
            return ShownMarks(byCharacter, marks.map { it.facet to it.character.toString() }.toSet())
        }
    }
}

/**
 * The marks of a work's characters as they are shown by its values ([of]): a character's own in the facet it is
 * answered in, and of a pairing those of its two members, the first member's first.
 */
class ShownMarks(
    private val byCharacter: Map<String, List<ShownMark>>,
    private val answered: Set<Pair<String, String>>,
) {
    /** The marks shown by the value [key] of the [facet]; none of a value of no marks. */
    fun of(facet: String, key: String): List<ShownMark>? =
        if ((facet to key) in answered) byCharacter[key]
        else if (facet != UniverseFacets.PAIRINGS) null
        else
            UniverseFacet.members(key)?.let { (a, b) ->
                (byCharacter[a].orEmpty() + byCharacter[b].orEmpty()).takeIf { it.isNotEmpty() }
            }
}
