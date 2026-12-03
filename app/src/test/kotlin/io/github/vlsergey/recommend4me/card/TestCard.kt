package io.github.vlsergey.recommend4me.card

import io.github.vlsergey.recommend4me.matrix.CardLoss
import io.github.vlsergey.recommend4me.matrix.CardLosses
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/**
 * THE CARD OF THE TESTS, as [io.github.vlsergey.recommend4me.FakeSites] are their sites: what the application listens
 * to of its card ([CardRestart]), lost when a scenario says so ([lose]) — every time it says so, as the card of every
 * process the application is started again in. The process's own card (`CardHealth.PROCESS`) is left the process's:
 * every other test's work on the card goes on.
 */
class TestCard : CardLosses {
    private val listeners = CopyOnWriteArrayList<(CardLoss) -> Unit>()

    override fun whenLost(listener: (CardLoss) -> Unit) {
        listeners += listener
    }

    /** The card lost by the error of CUDA [status] of [what], now: whoever listens told. */
    fun lose(status: Int, what: String) {
        val loss = CardLoss(status, what, Instant.now())
        listeners.forEach { it(loss) }
    }
}
