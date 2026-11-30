package io.github.vlsergey.recommend4me.card

import io.github.vlsergey.recommend4me.BaseTest
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * The process ended at once ends with the code asked for: what run.bat starts the application again of when the card is
 * lost to it. A process of its own is ended, not the tests'.
 */
class ProcessEndTest : BaseTest() {
    @Test
    fun `a process ended at once ends with the code asked for`() {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val process =
            ProcessBuilder(
                    java,
                    "--enable-native-access=ALL-UNNAMED",
                    "-cp",
                    System.getProperty("java.class.path"),
                    ProcessEndedAtOnce::class.java.name,
                )
                .inheritIO()
                .start()
        assertTrue(process.waitFor(WAIT_S, TimeUnit.SECONDS), "the process did not end")
        assertEquals(CardRestart.EXIT_CODE, process.exitValue())
    }

    private companion object {
        const val WAIT_S = 30L
    }
}

/** A process that ends itself at once with the code of a card lost ([ProcessEnd]). */
object ProcessEndedAtOnce {
    @JvmStatic
    fun main(args: Array<String>) {
        ProcessEnd.now(CardRestart.EXIT_CODE)
    }
}
