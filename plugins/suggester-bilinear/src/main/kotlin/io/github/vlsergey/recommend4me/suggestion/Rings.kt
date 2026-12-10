package io.github.vlsergey.recommend4me.suggestion

/**
 * THE RINGS OF THE REMEMBERED STEPS OF THE SEARCHES OF A ROUND ([Searches]): of every slot, how many of the last steps
 * and changes of the gradient stand for its inverse Hessian and where the oldest of them is among the [Searches.MEMORY]
 * places of its own — the vectors of a step at [Searches.STEPS] and [Searches.CHANGES] of that place, and its ρ at
 * [Searches.RHO] of it.
 */
internal class Rings(slots: Int) {
    private val counts = IntArray(slots)
    private val oldest = IntArray(slots)

    /** How many steps the [slot] remembers. */
    fun count(slot: Int) = counts[slot]

    /** Where the [r]th remembered step of the [slot] is in its ring. */
    fun at(slot: Int, r: Int) = (oldest[slot] + r) % Searches.MEMORY

    /** Where the last remembered step of the [slot] is: the latest of them. */
    fun last(slot: Int) = at(slot, counts[slot] - 1)

    /** Where a step of the [slot] taken now goes: over the oldest one when the ring is full. */
    fun next(slot: Int) = at(slot, counts[slot])

    /** A step of the [slot] remembered: the oldest forgotten where the ring was full. */
    fun grew(slot: Int) {
        if (counts[slot] < Searches.MEMORY) counts[slot]++ else oldest[slot] = at(slot, 1)
    }

    /** Every step of the [slot] forgotten: of a direction that no longer descends. */
    fun forgot(slot: Int) {
        counts[slot] = 0
        oldest[slot] = 0
    }
}
