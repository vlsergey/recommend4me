package io.github.vlsergey.recommend4me.onnx

import ai.onnxruntime.OrtSession
import io.github.vlsergey.recommend4me.matrix.CardHealth
import java.lang.ref.WeakReference
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(KeptSessions::class.java)

/**
 * THE SESSIONS OF THE GRAPHS KEPT BETWEEN THEIR RUNS, of an [Onnx], and whether each runs on the card: opened by [open]
 * on the first run — on the card or not, as it tells — and kept, opening costing seconds. The card set aside by the
 * user ([CardHealth.aside], the background paused) or given back, every one is closed as soon as no run holds one — the
 * graphs' weights and the runtime's arenas let go of the card — and opened again as it is asked for, where the card
 * then lets it.
 */
internal class KeptSessions(card: CardHealth, private val open: (model: OnnxModel, threads: Int) -> Opened) {
    /** A session opened, and whether it runs on the card. */
    class Opened(val session: OrtSession, val onCard: Boolean)

    /** Opening and running both hold the entry. Only callers of this graph wait on its first open. */
    private class Entry {
        var runs = 0
        var opened: Opened? = null
    }

    private val sessions = HashMap<String, Entry>()

    init {
        // Told by the card through a weak reference: a runtime of a test, dropped, is not held by the process's card
        val self = WeakReference(this)
        card.whenSetAside { self.get()?.placeChanged() }
    }

    /**
     * [body] given the session of [model], opened if none is kept — [threads] of a run on the processor —, held for its
     * time: the card set aside meanwhile, it is closed once the last run holding one ends.
     */
    fun <T> holding(model: OnnxModel, threads: Int, body: (Opened) -> T): T {
        val name = model.name
        val entry = synchronized(this) { sessions.getOrPut(name, ::Entry).also { it.runs++ } }
        try {
            val opened = synchronized(entry) { entry.opened ?: open(model, threads).also { entry.opened = it } }
            return body(opened)
        } finally {
            val retired =
                synchronized(this) {
                    entry.runs--
                    entry.runs == 0 && sessions[name] !== entry
                }
            if (retired) entry.opened?.session?.close()
        }
    }

    /** The card set aside or given back: the sessions kept closed now, or once the last run holding one ends. */
    private fun placeChanged() {
        // New callers must use the new device even if another graph is still opening or running on the old one.
        val idle = synchronized(this) { sessions.values.filter { it.runs == 0 }.also { sessions.clear() } }
        if (idle.isNotEmpty()) log.info("{} idle sessions released on device change", idle.size)
        idle.forEach { it.opened?.session?.close() }
    }
}
