package io.github.vlsergey.recommend4me

import org.junit.platform.launcher.LauncherSession
import org.junit.platform.launcher.LauncherSessionListener
import org.springframework.context.ConfigurableApplicationContext

/**
 * THE APPLICATION OF THE TESTS STOPPED AS THE USER STOPS IT, once every test of the process has run: its context closed
 * while the process lives — the queue closed first, every store after it —, not by the hook of the process's end, which
 * runs beside the others' (the tool counting what the tests called among them) in no order. So the stop is run, and
 * counted, as every test's code is.
 */
class ApplicationStop : LauncherSessionListener {
    override fun launcherSessionClosed(session: LauncherSession) {
        started?.close()
    }

    companion object {
        /** The application the tests started, told by [BaseTest]: none in a process of no test of the application. */
        @Volatile var started: ConfigurableApplicationContext? = null
    }
}
