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
internal class KeptSessions(card: CardHealth, private val open: (name: String, threads: Int) -> Opened) {
    /** A session opened, and whether it runs on the card. */
    class Opened(val session: OrtSession, val onCard: Boolean)

    private val sessions = HashMap<String, Opened>()

    /** How many runs hold a session kept now. */
    private var runs = 0

    /** Whether the sessions kept are of a place the card no longer is in: closed once no run holds one. */
    private var stale = false

    init {
        // Told by the card through a weak reference: a runtime of a test, dropped, is not held by the process's card
        val self = WeakReference(this)
        card.whenSetAside { self.get()?.placeChanged() }
    }

    /**
     * [body] given the session of the graph [name], opened if none is kept — [threads] of a run on the processor —,
     * held for its time: the card set aside meanwhile, it is closed once the last run holding one ends.
     */
    fun <T> holding(name: String, threads: Int, body: (Opened) -> T): T {
        // Held once opened: a graph that does not open holds nothing
        val opened = synchronized(this) { sessions.getOrPut(name) { open(name, threads) }.also { runs++ } }
        try {
            return body(opened)
        } finally {
            synchronized(this) {
                runs--
                if (stale && runs == 0) closeKept()
            }
        }
    }

    /** The card set aside or given back: the sessions kept closed now, or once the last run holding one ends. */
    @Synchronized
    private fun placeChanged() {
        stale = true
        if (runs == 0) closeKept()
    }

    /** Every session kept closed — what it held on the card let go —, opened again as it is asked for. */
    private fun closeKept() {
        if (sessions.isNotEmpty()) log.info("{} sessions closed: the card set aside or given back", sessions.size)
        sessions.values.forEach { it.session.close() }
        sessions.clear()
        stale = false
    }
}
