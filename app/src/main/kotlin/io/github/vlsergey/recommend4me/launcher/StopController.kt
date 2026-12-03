package io.github.vlsergey.recommend4me.launcher

import io.github.vlsergey.recommend4me.api.LauncherApi
import io.github.vlsergey.recommend4me.background.Background
import java.time.Duration
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory
import org.springframework.boot.SpringApplication
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

private val log = LoggerFactory.getLogger(StopController::class.java)

/**
 * THE APPLICATION STOPPED AS IT SHOULD BE, by the user's command (2026-10-17): the context closed — every database
 * closed, its file whole; the executors of the background stopped — and the process ended, the window it runs in closed
 * with it. Never killed: a database killed in the middle of its writing, its compaction, was lost (2026-10-16). The
 * request is answered first; the stop is begun by the background after, not on the request's thread.
 */
@RestController
@NotForTests
class StopController(private val context: ConfigurableApplicationContext, private val background: Background) :
    LauncherApi {

    override fun stopApplication(): ResponseEntity<Unit> {
        log.info("Stopping, as asked")
        // The answer sent before the server stops
        background.later("stop", Duration.ofMillis(ANSWERED_MILLIS)) { exitProcess(SpringApplication.exit(context)) }
        return ResponseEntity.accepted().build()
    }

    private companion object {
        /** Long enough for the answer to leave. */
        const val ANSWERED_MILLIS = 500L
    }
}
