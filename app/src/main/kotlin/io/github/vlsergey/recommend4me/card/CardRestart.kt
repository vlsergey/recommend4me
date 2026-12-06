package io.github.vlsergey.recommend4me.card

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.matrix.CardHealth
import io.github.vlsergey.recommend4me.matrix.CardLoss
import io.github.vlsergey.recommend4me.matrix.CardLosses
import io.github.vlsergey.recommend4me.settings.Settings
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(CardRestart::class.java)

/** The card lost to the process ([loss]), and whether the application starts itself again of it ([restarting]). */
class CardState(val loss: CardLoss, val restarting: Boolean)

/**
 * THE APPLICATION STARTED AGAIN WHEN THE CARD IS LOST TO IT (owner, 2026-11-29: not on the processor till the user
 * starts it again by hand): a sticky error of the card's context — an illegal access of memory, CUDA error 700 — is not
 * got over in the process, ONNX Runtime opening no session on the card again ([CardHealth]); so the application stops
 * as the user's stop stops it and ends with [EXIT_CODE] ([ApplicationEnd]), and run.bat starts it again in its window,
 * the card's context made anew. Till then the work goes on the processor, and the interface tells the card lost
 * ([state]). The card is the process's ([ProcessCard]); the tests lose one of their own.
 *
 * Lost again within [QUIET] of the last start for it — an error that comes back of the same work —, it starts nothing
 * again: the application goes on without the card till the user starts it, told so, never a start after a start.
 */
@Component
class CardRestart(
    private val background: Background,
    private val settings: Settings,
    private val card: CardLosses,
    private val end: ApplicationEnd,
) {
    @Volatile private var held: CardState? = null

    /** Whether the card is listened to: once, however often the application is told it is ready. */
    private val listening = AtomicBoolean()

    /** The card lost to the process, and what is done of it; null while it is the process's. */
    val state: CardState?
        get() = held

    @EventListener(ApplicationReadyEvent::class)
    fun ready() {
        if (listening.compareAndSet(false, true)) card.whenLost(::lost)
    }

    private fun lost(loss: CardLoss) {
        val last = settings.get(RESTARTED)?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val restarting = due(last, loss.at)
        held = CardState(loss, restarting)
        if (!restarting) {
            log.error(
                "The card is lost again within {} of the start made for its loss ({}): the application goes on " +
                    "without it, on the processor, till it is started again",
                QUIET,
                last,
            )
            return
        }
        settings.set(RESTARTED, loss.at.toString())
        log.error("The card is lost to the process: the application stops and starts again, the card made anew")
        // A moment for the interface to tell it, then the stop of the user's and the code run.bat starts it again of
        background.later("restart", TOLD) { end.endWith(EXIT_CODE) }
    }

    companion object {
        /**
         * The code the application ends with to be started again (EX_TEMPFAIL of sysexits): run.bat starts it again of
         * this code alone.
         */
        const val EXIT_CODE = 75

        /** The last start made for the card's loss, kept across the start: what tells a loss come back. */
        private const val RESTARTED = "card.restartedAt"

        /** Within this of the last start made for it, a loss starts nothing again. */
        private val QUIET: Duration = Duration.ofHours(1)

        /** The time the interface is given to tell the card lost before the stop. */
        private val TOLD: Duration = Duration.ofSeconds(5)

        /** Whether a loss [at] starts the application again: of no start made for it within [QUIET] before ([last]). */
        private fun due(last: Instant?, at: Instant): Boolean = last == null || Duration.between(last, at) >= QUIET
    }
}

/**
 * The card of the process, as the application has it ([CardHealth.PROCESS]): what [CardRestart] listens to, and what
 * the pause of the background works sets aside ([io.github.vlsergey.recommend4me.task.BackgroundPause]).
 */
@Configuration
class ProcessCard {
    /**
     * One bean of both: Spring tells the beans by the type of the object made, and one object given by two methods
     * would be two beans of each (2026-12-06, the start of aa88a260 failed so).
     */
    @Bean fun cardOfProcess(): CardHealth = CardHealth.PROCESS
}
