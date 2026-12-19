package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.background.Threads
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InputsAheadTest {
    private val opened = ConcurrentLinkedQueue<Int>()
    private val closed = ConcurrentLinkedQueue<Int>()

    private inner class Input(val id: Int) : AutoCloseable {
        init {
            opened.add(id)
        }

        override fun close() {
            closed.add(id)
        }
    }

    @Test
    fun `two concurrent readers hand over one ordered stream including its short tail`() {
        val ready = CountDownLatch(2)
        val visited = ArrayList<Int>()
        Threads().use { background ->
            InputsAhead.walk(
                background,
                (0..4).toList(),
                {},
                { id ->
                    ready.countDown()
                    assertTrue(ready.await(5, TimeUnit.SECONDS))
                    Input(id)
                },
            ) { id, input ->
                assertEquals(input.id, id)
                assertEquals(visited, closed.toList())
                visited.add(id)
            }
        }
        assertEquals((0..4).toList(), visited)
        assertEquals(visited, closed.toList())
    }

    @Test
    fun `a failed reader leaves no inputs open even when another read succeeds`() {
        Threads().use { background ->
            assertFailsWith<IllegalStateException> {
                InputsAhead.walk(
                    background,
                    (0..5).toList(),
                    {},
                    { id ->
                        check(id != 2)
                        Input(id)
                    },
                ) { _, _ ->
                }
            }
        }
        assertEquals(listOf(0, 1, 3), opened.sorted())
        assertEquals(opened.sorted(), closed.sorted())
    }

    @Test
    fun `the current and prefetched rows close on cancellation and on a failed product`() {
        for (cancel in listOf(false, true)) {
            var checks = 0
            assertFailsWith<IllegalStateException> {
                InputsAhead.walk(
                    HeldBackground(),
                    (0..3).toList(),
                    { check(!cancel || ++checks < 2) },
                    ::Input,
                ) { _, _ ->
                    error("product failed")
                }
            }
            assertEquals(opened.sorted(), closed.sorted())
        }
    }
}
