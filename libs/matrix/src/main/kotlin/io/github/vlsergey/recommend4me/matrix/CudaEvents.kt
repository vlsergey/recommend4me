package io.github.vlsergey.recommend4me.matrix

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout

@OnCard
internal class CudaEventFunctions(private val runtime: SymbolLookup) {
    private val ptr = ValueLayout.ADDRESS

    private fun function(name: String, vararg arguments: ValueLayout) =
        Cublas.handleOf(runtime, name, FunctionDescriptor.of(ValueLayout.JAVA_INT, *arguments))

    val create = function("cudaEventCreate", ptr)
    val record = function("cudaEventRecord", ptr, ptr)
    val elapsed = function("cudaEventElapsedTime", ptr, ptr, ptr)
    val destroy = function("cudaEventDestroy", ptr)
}

/**
 * A sequence of timestamps inserted without draining the device. Read only after a blocking download on the same
 * stream. The caller owns the card lock while recording and reading a sequence.
 */
@OnCard
class CudaEvents(card: Cublas, count: Int) : AutoCloseable {
    private val api = card.eventFunctions
    private val events = ArrayList<MemorySegment>(count)
    private var next = 0

    init {
        Arena.ofConfined().use { arena ->
            val out = arena.allocate(ValueLayout.ADDRESS)
            repeat(count) {
                val status = api.create.invokeExact(out) as Int
                if (status != 0) {
                    close()
                    error("CUDA event creation failed with $status")
                }
                events.add(out.get(ValueLayout.ADDRESS, 0))
            }
        }
    }

    fun mark(): Int {
        val index = next++
        val status = api.record.invokeExact(events[index], MemorySegment.NULL) as Int
        check(status == 0) { "CUDA event recording failed with $status" }
        return index
    }

    /** Elapsed nanoseconds for each consecutive interval, indexed by the starting mark. */
    fun intervals(): LongArray =
        Arena.ofConfined().use { arena ->
            check(next == events.size)
            val out = arena.allocate(ValueLayout.JAVA_FLOAT)
            next = 0
            LongArray(events.size - 1) { i ->
                val status = api.elapsed.invokeExact(out, events[i], events[i + 1]) as Int
                check(status == 0) { "CUDA event timing failed with $status" }
                (out.get(ValueLayout.JAVA_FLOAT, 0) * NANOS_PER_MS).toLong()
            }
        }

    override fun close() {
        for (event in events) api.destroy.invokeExact(event) as Int
        events.clear()
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000.0
    }
}
