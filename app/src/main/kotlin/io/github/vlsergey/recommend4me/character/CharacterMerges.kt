package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.universe.CharacterMergeEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * THE CHARACTERS MERGED, TOLD once the dictionary keeps them and the works' answers on them moved
 * ([CharacterAnswersMerge]): what the plugins keep of a character merged away is of the one kept
 * ([CharacterMergeEvent]), and the works whose answers moved are read anew ([WorkChangeEvent]).
 */
@Component
class CharacterMerges(private val events: ApplicationEventPublisher) {

    /** The characters [merged] told, in their order. */
    fun told(merged: List<CharacterMerged>) = merged.forEach { m ->
        events.publishEvent(CharacterMergeEvent(m.from, m.into))
        m.items.forEach { (source, items) -> events.publishEvent(WorkChangeEvent(source, items)) }
    }
}
