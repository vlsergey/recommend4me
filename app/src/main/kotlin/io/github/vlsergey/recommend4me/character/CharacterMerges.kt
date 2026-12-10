package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.universe.CharacterMergeEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * THE CHARACTERS MERGED OR RELATED, TOLD once the dictionary keeps them: of a character merged away, the works' answers
 * on it moved ([CharacterAnswersMerge]), what the plugins keep of it is of the one kept ([CharacterMergeEvent]); of one
 * merged into another or parted from it, both kept ([CharacterMerging]), what the models learn is other
 * ([CharacterRelationChangeEvent]); either way the works whose answers are read otherwise are read anew
 * ([WorkChangeEvent]).
 */
@Component
class CharacterMerges(private val events: ApplicationEventPublisher) {

    /** The [changes] told, in their order. */
    fun told(changes: List<CharacterChange>) {
        changes.forEach { m ->
            if (m is CharacterMerged) events.publishEvent(CharacterMergeEvent(m.from, m.into))
            m.items.forEach { (source, items) -> events.publishEvent(WorkChangeEvent(source, items)) }
        }
        if (changes.any { it is CharacterRelated }) events.publishEvent(CharacterRelationChangeEvent)
    }
}
