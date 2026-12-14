package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.CharacterMergeEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * THE CHARACTERS MERGED OR RELATED, TOLD once the dictionary keeps them: of a character merged away, the works' answers
 * on it moved ([CharacterAnswersMerge]), what the plugins keep of it is of the one kept ([CharacterMergeEvent]); of one
 * merged into another or parted from it, both kept ([CharacterMerging]), what the models learn is other
 * ([CharacterRelationChangeEvent]); either way the works whose answers are read otherwise are read anew
 * ([WorkChangeEvent]), and the universes the characters are of made anew at once ([CharacterUniverses]).
 */
@Component
class CharacterMerges(private val events: ApplicationEventPublisher, private val stores: Stores) {

    /** The [changes] told, in their order. */
    fun told(changes: List<CharacterChange>) {
        val characters = changes.flatMap { m ->
            when (m) {
                is CharacterMerged -> listOf(m.from, m.into)
                is CharacterRelated -> m.characters
            }
        }
        if (characters.isNotEmpty())
            stores.types.firstOrNull { it.type.universes }?.universes?.cast?.remakeOfCharacters(characters)
        changes.forEach { m ->
            if (m is CharacterMerged) events.publishEvent(CharacterMergeEvent(m.from, m.into))
            m.items.forEach { (source, items) -> events.publishEvent(WorkChangeEvent(source, items)) }
        }
        if (changes.any { it is CharacterRelated }) events.publishEvent(CharacterRelationChangeEvent)
    }
}
