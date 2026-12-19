package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.OnCard
import java.lang.foreign.MemorySegment

/** Inputs shared by the groups of a choice. All rooms belong to the scored portion, under its card lock. */
@OnCard
internal class ChoiceOnCard(
    private val task: SuggestionTask,
    private val room: (String, Long) -> Cublas.DeviceBytes,
    private val pinned: (String, Long) -> Cublas.Pinned,
) {
    class Common(
        val rows: MemorySegment,
        val closedFrom: MemorySegment,
        val closedValues: MemorySegment,
        val exFrom: MemorySegment,
        val exValues: MemorySegment,
        val cutoff: Any,
    )

    // Only the columns differ between groups. Both rooms live with these scores, under the card lock.
    private var uploaded: ChoiceRows? = null
    private lateinit var common: Common

    fun shared(choice: ChoiceRows): Common {
        if (choice === uploaded) return common
        val rows = choice.rows
        val count = rows.size
        val closed = choice.closed
        val closedSize = closed.sumOf { it.size }
        val exSize = rows.sumOf { task.examples[it].size }
        val ins = IntArray(count + 2 * (count + 1) + closedSize + exSize)
        rows.copyInto(ins)
        val exFrom = count + laid(ins, count, count) { closed[it] }
        laid(ins, exFrom, count) { task.examples[rows[it]] }
        val input = send("rows", ins)
        fun at(int: Int) = input.at(int.toLong() * Int.SIZE_BYTES)
        val cutoff: Any =
            choice.likely?.let { room("cutoff", it.size.toLong() * Float.SIZE_BYTES).also { r -> r.upload(it) } }
                ?: MemorySegment.NULL
        common = Common(at(0), at(count), at(2 * count + 1), at(exFrom), at(exFrom + count + 1), cutoff)
        uploaded = choice
        return common
    }

    fun send(name: String, ins: IntArray): Cublas.DeviceBytes {
        val bytes = ins.size.toLong() * Int.SIZE_BYTES
        val staging = pinned("in", bytes)
        staging.put(0, ins)
        return room(name, bytes).also { it.upload(staging, bytes) }
    }

    /**
     * Of [lists] one after another, laid out in [into] from int [at] on: where each begins among them, of their
     * number + 1, then all of them; the ints written.
     */
    private fun laid(into: IntArray, at: Int, count: Int, lists: (Int) -> IntArray): Int {
        val values = at + count + 1
        var n = 0
        for (r in 0 until count) {
            into[at + r] = n
            val list = lists(r)
            list.copyInto(into, values + n)
            n += list.size
        }
        into[at + count] = n
        return count + 1 + n
    }
}
