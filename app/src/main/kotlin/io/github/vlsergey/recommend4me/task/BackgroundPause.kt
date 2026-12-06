package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.matrix.CardUse
import org.springframework.stereotype.Component

/**
 * THE BACKGROUND WORKS PAUSED BY THE USER, from the page of the background works, and let go on (owner, 2026-12-06:
 * "make it possible to pause every background work, and to resume it, from the page of the background works"; "this
 * must also unload everything from the GPU's memory"): no work of the queue begins ([Tasks.paused]), and the card is
 * set aside ([CardUse]) — the graphs kept on it let go, what the requests compute meanwhile (the line searched for, the
 * work opened) computed on the processor. Kept across a start: paused before it, paused after it.
 */
@Component
class BackgroundPause(private val tasks: Tasks, private val card: CardUse) {
    init {
        if (tasks.paused) card.setAside(true)
    }

    /** Whether the background works are paused. */
    val paused: Boolean
        get() = tasks.paused

    /**
     * The background works [paused], or let go on: paused, no work begins before the card is set aside; going on, the
     * card is given back before the first of them begins.
     */
    fun pause(paused: Boolean) {
        if (paused) {
            tasks.paused = true
            card.setAside(true)
        } else {
            card.setAside(false)
            tasks.paused = false
        }
    }
}
