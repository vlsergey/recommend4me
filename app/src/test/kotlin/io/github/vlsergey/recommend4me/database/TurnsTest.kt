package io.github.vlsergey.recommend4me.database

import java.util.Collections
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The turns of a file: while a work reads, a request of the browser and another work wait — the request goes first,
 * though it came after; one at a time, every one in the end.
 */
class TurnsTest {
    private val turns = Turns { Thread.currentThread().name.startsWith(REQUEST) }
    private val order: MutableList<String> = Collections.synchronizedList(ArrayList())

    private fun taking(name: String, io: () -> Unit = {}): Thread =
        Thread.ofPlatform().name(name).start { turns.take { order += name.also { io() } } }

    /** Till [thread] waits for its turn. */
    private fun waits(thread: Thread) {
        while (thread.state != Thread.State.TIMED_WAITING) Thread.onSpinWait()
    }

    @Test
    fun `a request goes before the works waiting, though it came after them`() {
        val held = CountDownLatch(1)
        val reading = CountDownLatch(1)
        val first =
            taking("work-1") {
                reading.countDown()
                held.await()
            }
        reading.await()
        val work = taking("work-2").also(::waits)
        val request = taking("$REQUEST-1").also(::waits)
        held.countDown()
        listOf(first, work, request).forEach(Thread::join)
        assertEquals(listOf("work-1", "$REQUEST-1", "work-2"), order)
    }

    private companion object {
        const val REQUEST = "request"
    }
}
