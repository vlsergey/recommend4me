package io.github.vlsergey.recommend4me.card

import io.github.vlsergey.recommend4me.launcher.NotForTests
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import org.springframework.boot.ExitCodeGenerator
import org.springframework.boot.SpringApplication
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.stereotype.Component

/**
 * The application ended with a code, as the user's stop ends it: of the application, its context closed and its process
 * ended ([ApplicationEnded]); of the tests, whose one application ends never, the code asked kept.
 */
fun interface ApplicationEnd {
    /** The application ended with the [code] the process ends with. */
    fun endWith(code: Int)
}

/**
 * The application stopped as the user's stop stops it — the work running waited for, every database closed whole — and
 * its process then ended at once with the code ([ProcessEnd]), the card's drivers told nothing. The stop of the
 * process: no test runs it ([NotForTests]).
 */
@Component
@NotForTests
class ApplicationEnded(private val context: ConfigurableApplicationContext) : ApplicationEnd {
    override fun endWith(code: Int) {
        ProcessEnd.now(SpringApplication.exit(context, ExitCodeGenerator { code }))
    }
}

/**
 * THE PROCESS ENDED AT ONCE, its code set before anything of it is torn down: of a card lost to it, the driver's
 * teardown of the faulted context held the process's end for 13 minutes, till the watchdog of the card reset it
 * (2026-11-30, 01:05 to 01:18), and its code was no longer the one asked for — run.bat, starting the application again
 * of that code alone, started nothing. On Windows the process is terminated (`TerminateProcess` of kernel32): its code
 * fixed as it is called, no library told of the process's end; elsewhere the JVM halts. Called once every database is
 * closed: nothing of the application is left to end. The stop of the process, as the stop of the user's: no test runs
 * it ([NotForTests]).
 */
@NotForTests
internal object ProcessEnd {
    fun now(code: Int): Nothing {
        if (System.getProperty("os.name").startsWith("Windows")) terminated(code)
        Runtime.getRuntime().halt(code)
        error("The process went on after it was halted")
    }

    private fun terminated(code: Int) {
        val linker = Linker.nativeLinker()
        val kernel = SymbolLookup.libraryLookup("kernel32", Arena.global())
        val current =
            linker.downcallHandle(
                kernel.find("GetCurrentProcess").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.ADDRESS),
            )
        val terminate =
            linker.downcallHandle(
                kernel.find("TerminateProcess").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT),
            )
        terminate.invokeWithArguments(current.invokeWithArguments(), code)
    }
}
