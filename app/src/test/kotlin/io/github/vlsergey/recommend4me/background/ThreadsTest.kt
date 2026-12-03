package io.github.vlsergey.recommend4me.background

import io.github.vlsergey.recommend4me.BaseTest
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * THE BACKGROUND OF THE APPLICATION AS IT RUNS OUTSIDE THE TESTS, ITS THREADS ([Threads], owner, 2026-12-03: "the rest
 * we try to cover"): the tests of the application hold their background and run it when they say ([HeldBackground]);
 * here the threads themselves, made as the application makes them ([BackgroundThreads]). What is started runs on a
 * thread of its own, awaited or interrupted; what is begun later begins once its delay passes, or never when taken
 * back; the rounds go on after a round that failed, till they are stopped; what runs side by side gives every result in
 * the order asked, and a failure its own cause.
 */
class ThreadsTest : BaseTest() {
    private val threads = BackgroundThreads().background() as Threads

    @Test
    fun `the background's threads start, begin later, go round and run side by side`() {
        threads.use { background ->
            // Started: on a thread of its own, awaited; one waiting interrupted
            val ran = CountDownLatch(1)
            assertTrue(background.start("started") { ran.countDown() }.await(WAIT))
            assertTrue(ran.await(SECONDS, TimeUnit.SECONDS))
            val waiting = background.start("waiting") { runCatching { Thread.sleep(WAIT.toMillis()) } }
            waiting.interrupt()
            assertTrue(waiting.await(WAIT), "an interrupted work ends")

            // Begun later: once its delay passes; one taken back, never
            val later = CountDownLatch(1)
            background.later("later", Duration.ofMillis(1)) { later.countDown() }
            assertTrue(later.await(SECONDS, TimeUnit.SECONDS))
            val never = AtomicInteger()
            background.later("never", WAIT) { never.incrementAndGet() }.cancel()

            // The rounds: a failing one told, the next done all the same, till they are stopped
            val rounds = AtomicInteger()
            val twice = CountDownLatch(2)
            val going =
                background.every("rounds", Duration.ZERO, Duration.ofMillis(1)) {
                    twice.countDown()
                    if (rounds.incrementAndGet() == 1) error("the first round fails")
                }
            assertTrue(twice.await(SECONDS, TimeUnit.SECONDS), "a round after the failing one")
            going.stop(WAIT)

            // Side by side: every result in the order asked; a failure thrown as its own cause; none of nothing
            assertEquals(listOf(1, 2, 3), background.sideBySide("side", 2, listOf({ 1 }, { 2 }, { 3 })))
            assertFailsWith<IllegalStateException> {
                background.sideBySide("failing", 2, listOf({ 1 }, { error("a task fails") }))
            }
            assertEquals(emptyList(), background.sideBySide("none", 2, emptyList<() -> Int>()))
            assertEquals(0, never.get(), "a work taken back before its time does not begin")
        }
    }

    private companion object {
        val WAIT: Duration = Duration.ofSeconds(10)
        const val SECONDS = 10L
    }
}
