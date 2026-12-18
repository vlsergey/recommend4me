package io.github.vlsergey.recommend4me.background

import java.nio.ByteBuffer
import java.nio.channels.Pipe
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.Timeout

/**
 * The background of the application as it runs outside the tests, its threads ([Threads], owner, 2026-12-03: "the rest
 * we try to cover"), made as the application makes them ([BackgroundThreads]): no scenario's, whose background is held
 * and run when they say — the threads themselves, no user's to see. What is started runs on a thread of its own; a
 * later one waits for its delay; the waits here are of real threads, bounded.
 */
class ThreadsTest {
    private val background = BackgroundThreads().background() as Threads

    @AfterTest fun closed() = background.close()

    @Test
    fun `a work started runs on a thread of its own, awaited`() {
        val ran = CountDownLatch(1)
        assertTrue(background.start("started") { ran.countDown() }.await(WAIT))
        assertTrue(ran.await(SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun `a work started and waiting, interrupted, ends`() {
        val waiting = background.start("waiting") { runCatching { Thread.sleep(WAIT.toMillis()) } }
        waiting.interrupt()
        assertTrue(waiting.await(WAIT), "an interrupted work ends")
    }

    @Test
    fun `a work begun later begins once its delay passes`() {
        val later = CountDownLatch(1)
        background.later("later", Duration.ofMillis(1)) { later.countDown() }
        assertTrue(later.await(SECONDS, TimeUnit.SECONDS))
    }

    /** Its time far beyond the test's: it begins at none of it, while one begun after it begins. */
    @Test
    fun `a work begun later, taken back before its time, never begins`() {
        val began = AtomicInteger()
        background.later("never", WAIT) { began.incrementAndGet() }.cancel()
        val later = CountDownLatch(1)
        background.later("later", Duration.ofMillis(1)) { later.countDown() }
        assertTrue(later.await(SECONDS, TimeUnit.SECONDS))
        assertEquals(0, began.get())
    }

    @Test
    fun `the rounds go on after a round that failed, till they are stopped`() {
        val rounds = AtomicInteger()
        val twice = CountDownLatch(2)
        val going =
            background.every("rounds", Duration.ZERO, Duration.ofMillis(1)) {
                twice.countDown()
                if (rounds.incrementAndGet() == 1) error("the first round fails")
            }
        assertTrue(twice.await(SECONDS, TimeUnit.SECONDS), "a round after the failing one")
        going.stop(WAIT)
    }

    @Test
    fun `works side by side give every result in the order asked, a failure its own cause, none of nothing`() {
        assertEquals(listOf(1, 2, 3), background.sideBySide("side", 2, listOf({ 1 }, { 2 }, { 3 })))
        assertFailsWith<IllegalStateException> {
            background.sideBySide("failing", 2, listOf({ 1 }, { error("a task fails") }))
        }
        assertEquals(emptyList(), background.sideBySide("none", 2, emptyList<() -> Int>()))
    }

    @Test
    @Timeout(SECONDS)
    fun `a failed worker lets a sibling finish its channel read before returning the failure`() {
        val ready = CountDownLatch(1)
        val failure = IllegalStateException("connection timeout")
        val bytes = AtomicInteger()
        val pipe = Pipe.open()
        pipe.source().use { source ->
            pipe.sink().use { sink ->
                val fail = {
                    check(ready.await(SECONDS, TimeUnit.SECONDS))
                    background.later("write", Duration.ofMillis(100)) { sink.write(ByteBuffer.allocate(1)) }
                    throw failure
                }
                val read = {
                    ready.countDown()
                    bytes.set(source.read(ByteBuffer.allocate(1)))
                }
                val thrown =
                    assertFailsWith<IllegalStateException> {
                        background.sideBySide("read", 2, listOf(fail, read))
                    }
                assertSame(failure, thrown)
                assertEquals(1, bytes.get())
                assertTrue(source.isOpen)
            }
        }
    }

    @Test
    fun `interrupting the caller still cancels the workers`() {
        val ready = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val worker = {
            ready.countDown()
            try {
                Thread.sleep(WAIT)
            } catch (_: InterruptedException) {
                cancelled.countDown()
            }
        }
        val caller = background.start("caller") { runCatching { background.sideBySide("waiting", 1, listOf(worker)) } }
        assertTrue(ready.await(SECONDS, TimeUnit.SECONDS))
        caller.interrupt()
        assertTrue(cancelled.await(SECONDS, TimeUnit.SECONDS))
        assertTrue(caller.await(WAIT))
    }

    private companion object {
        val WAIT: Duration = Duration.ofSeconds(10)
        const val SECONDS = 10L
    }
}
