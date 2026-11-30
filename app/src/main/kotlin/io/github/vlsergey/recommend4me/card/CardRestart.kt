package io.github.vlsergey.recommend4me.card

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.matrix.CardHealth
import io.github.vlsergey.recommend4me.matrix.CardLoss
import io.github.vlsergey.recommend4me.settings.Settings
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.boot.ExitCodeGenerator
import org.springframework.boot.SpringApplication
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(CardRestart::class.java)

/** The card lost to the process ([loss]), and whether the application starts itself again of it ([restarting]). */
class CardState(val loss: CardLoss, val restarting: Boolean)

/**
 * THE APPLICATION STARTED AGAIN WHEN THE CARD IS LOST TO IT (owner, 2026-11-29: not on the processor till the user
 * starts it again by hand): a sticky error of the card's context — an illegal access of memory, CUDA error 700 — is not
 * got over in the process, ONNX Runtime opening no session on the card again ([CardHealth]); so the application stops
 * as the user's stop stops it — the work running waited for, every database closed whole — with [EXIT_CODE] set before
 * the drivers tear anything down ([ProcessEnd]), and run.bat starts it again in its window, the card's context made
 * anew. Till then the work goes on the processor, and the interface tells the card lost ([state]).
 *
 * Lost again within [QUIET] of the last start for it — an error that comes back of the same work —, it starts nothing
 * again: the application goes on without the card till the user starts it, told so, never a start after a start.
 */
@Component
class CardRestart(
    private val context: ConfigurableApplicationContext,
    private val background: Background,
    private val settings: Settings,
) {
    @Volatile private var held: CardState? = null

    /** The card lost to the process, and what is done of it; null while it is the process's. */
    val state: CardState?
        get() = held

    @EventListener(ApplicationReadyEvent::class) fun ready() = CardHealth.PROCESS.whenLost(::lost)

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
        // A moment for the interface to tell it, then the stop of the user's, every database closed whole; the
        // process then ended at once with the code run.bat starts it again of, the card's drivers told nothing
        background.later("restart", TOLD) {
            ProcessEnd.now(SpringApplication.exit(context, ExitCodeGenerator { EXIT_CODE }))
        }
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
        val QUIET: Duration = Duration.ofHours(1)

        /** The time the interface is given to tell the card lost before the stop. */
        private val TOLD: Duration = Duration.ofSeconds(5)

        /** Whether a loss [at] starts the application again: of no start made for it within [QUIET] before ([last]). */
        fun due(last: Instant?, at: Instant): Boolean = last == null || Duration.between(last, at) >= QUIET
    }
}
