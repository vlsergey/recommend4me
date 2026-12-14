package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * THE CHARACTERS OF THE UNIVERSES OF NO ROW MADE AT A START: of a database made before they were kept, the universes
 * whose characters are read and that have no row of them ([UniverseCast.remakeUnmade]) made in the background — as the
 * data say, nothing made "just in case".
 */
@Component
class UniverseCastStart(private val stores: Stores, private val background: Background) {

    /** The application started: the universes of no row made. */
    @EventListener(ApplicationReadyEvent::class)
    fun started() {
        val universes = stores.types.firstOrNull { it.type.universes }?.universes ?: return
        background.start("universes-cast") { universes.cast.remakeUnmade() }
    }
}
