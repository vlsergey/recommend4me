package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.background.Background

/** Prepare a bounded window in parallel with the previous one's products. Only one worker advances the model. */
internal object InputsAhead {
    private const val READERS = 2

    /** One owner for the input, even when the caller is interrupted while an upload is in flight. */
    private class Slot<T : AutoCloseable> : AutoCloseable {
        private var value: T? = null
        private var closed = false

        @Synchronized
        fun put(input: T) {
            if (closed) input.close() else value = input
        }

        @Synchronized fun take(): T = checkNotNull(value).also { value = null }

        @Synchronized
        override fun close() {
            closed = true
            value?.close()
            value = null
        }
    }

    /** Visit in order and release each input immediately, including unread ones on failure or cancellation. */
    fun <P, T : AutoCloseable> walk(
        background: Background,
        portions: List<P>,
        checkpoint: () -> Unit,
        prepare: (P) -> T,
        visit: (P, T) -> Unit,
    ) {
        if (portions.isEmpty()) return
        checkpoint()
        var current = emptyList<Slot<T>>()
        try {
            // One empty window at the end lets the same worker consume the last (possibly short) one.
            for (start in 0 until portions.size + READERS step READERS) {
                val next = List((portions.size - start).coerceIn(0, READERS)) { Slot<T>() }
                val previous = current
                current = next
                val work = next.mapIndexed { i, slot -> { slot.put(prepare(portions[start + i])) } }
                val consume = {
                    previous.forEachIndexed { i, slot ->
                        checkpoint()
                        slot.take().use { visit(portions[start - READERS + i], it) }
                    }
                }
                try {
                    background.sideBySide("facet-inputs-ahead", READERS + 1, work + consume)
                } finally {
                    previous.forEach { it.close() }
                }
            }
        } finally {
            current.forEach { it.close() }
        }
    }
}
