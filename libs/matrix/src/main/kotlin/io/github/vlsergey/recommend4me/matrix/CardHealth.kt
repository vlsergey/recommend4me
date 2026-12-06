package io.github.vlsergey.recommend4me.matrix

import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(CardHealth::class.java)

/** The card lost to the process: the error of CUDA that told it ([status]), of [what], [at]. */
class CardLoss(val status: Int, val what: String, val at: Instant)

/**
 * The card is lost to the process ([CardHealth]): no room on it now nor ever in this process — the work goes on the
 * processor, as of no room ([NoCardRoom]).
 */
class CardLost(loss: CardLoss) :
    NoCardRoom("the card is lost to the process: CUDA error ${loss.status} of ${loss.what}")

/**
 * What tells the card lost to the process, every time it is: of the application, the process's health of its card
 * ([CardHealth.PROCESS]); of the tests of the application, a card of theirs, lost when a scenario says so.
 */
interface CardLosses {
    /** [listener] told when the card is lost — at once of one lost already. */
    fun whenLost(listener: (CardLoss) -> Unit)
}

/**
 * WHETHER THE PROCESS PUTS NEW WORK ON THE CARD: set aside by the user's pause of the background works (owner,
 * 2026-12-06: "pausing must unload everything from the GPU's memory"), given back as they go on. Of the application,
 * the process's ([CardHealth.PROCESS]); of the tests of the application, a card of theirs.
 */
interface CardUse {
    /** The card set [aside] — whoever keeps something on it lets it go, new work goes on the processor — or back. */
    fun setAside(aside: Boolean)
}

/**
 * WHETHER THE CARD IS STILL THE PROCESS'S: an error the card's context cannot get over — an illegal access of memory
 * (CUDA error 700) and the like, sticky — leaves every call after it failing, ONNX Runtime's too, till the process
 * ends: the context reset in the process (`cudaDeviceReset`), cuDNN inside ONNX Runtime opens no session again
 * (2026-11-29, CardResetTest). Told once ([lose]) by the first call that finds it — the card's free memory asked before
 * every piece of work on it ([FreeCardMemory]) —, every piece of work after it on the processor ([CardLost]); whoever
 * listens ([whenLost]) told, the application starting itself again. And whether the user set it aside ([aside]).
 */
class CardHealth : CardLosses, CardUse {
    @Volatile
    var lost: CardLoss? = null
        private set

    /**
     * Whether the card is set aside by the user ([setAside]): nothing new is put on it — a graph's session is opened on
     * the processor — and what is kept there is let go as soon as nothing runs on it.
     */
    @Volatile
    var aside = false
        private set

    private val listeners = CopyOnWriteArrayList<(CardLoss) -> Unit>()

    private val asideListeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

    /** [listener] told whenever the card is set aside or given back ([setAside]). */
    fun whenSetAside(listener: (Boolean) -> Unit) {
        asideListeners += listener
    }

    override fun setAside(aside: Boolean) {
        this.aside = aside
        log.info(if (aside) "The card is set aside: its memory let go" else "The card is given back to the work")
        asideListeners.forEach { it(aside) }
    }

    override fun whenLost(listener: (CardLoss) -> Unit) {
        listeners += listener
        lost?.let(listener)
    }

    /** The card lost: the error of CUDA [status] of [what], told once; what to throw. */
    fun lose(status: Int, what: String): CardLost {
        val first =
            synchronized(this) {
                val was = lost
                if (was != null) return CardLost(was)
                CardLoss(status, what, Instant.now()).also { lost = it }
            }
        log.error("The card is lost to the process: CUDA error {} of {}; the work goes on the processor", status, what)
        listeners.forEach { it(first) }
        return CardLost(first)
    }

    /** Of a card lost, what to throw: no card any more. */
    fun check() {
        lost?.let { throw CardLost(it) }
    }

    companion object {
        /** The process's: one card's context for the process, as one [Cublas]. */
        val PROCESS = CardHealth()
    }
}
