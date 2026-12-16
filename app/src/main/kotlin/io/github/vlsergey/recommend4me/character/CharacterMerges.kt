package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.CharacterMergeEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * THE CHARACTERS MERGED OR RELATED, TOLD once the dictionary keeps them: of a character merged away, the works' answers
 * on it moved ([CharacterAnswersMerge]), what the plugins keep of it is of the one kept ([CharacterMergeEvent]); of one
 * merged into another or parted from it, both kept ([CharacterMerging]), what the models learn is other
 * ([CharacterRelationChangeEvent], told of either: the works whose answers are read otherwise found by the changes of
 * the dictionary), and the universes the characters are of made anew at once ([CharacterUniverses]).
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
        changes.filterIsInstance<CharacterMerged>().forEach {
            events.publishEvent(CharacterMergeEvent(it.from, it.into))
        }
        if (changes.isNotEmpty()) events.publishEvent(CharacterRelationChangeEvent)
    }
}
