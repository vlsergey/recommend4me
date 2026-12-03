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
 * WHETHER THE CARD IS STILL THE PROCESS'S: an error the card's context cannot get over — an illegal access of memory
 * (CUDA error 700) and the like, sticky — leaves every call after it failing, ONNX Runtime's too, till the process
 * ends: the context reset in the process (`cudaDeviceReset`), cuDNN inside ONNX Runtime opens no session again
 * (2026-11-29, CardResetTest). Told once ([lose]) by the first call that finds it — the card's free memory asked before
 * every piece of work on it ([FreeCardMemory]) —, every piece of work after it on the processor ([CardLost]); whoever
 * listens ([whenLost]) told, the application starting itself again.
 */
class CardHealth : CardLosses {
    @Volatile
    var lost: CardLoss? = null
        private set

    private val listeners = CopyOnWriteArrayList<(CardLoss) -> Unit>()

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
