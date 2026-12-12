package io.github.vlsergey.recommend4me.suggestion

/**
 * WHERE THE TIME OF A FITTING WENT ([Descent]), summed over its steps: the making of every portion it walks — the
 * items' features, their pairs, the rooms of the products — before any step of it; the descent's own work (the moves of
 * the points); the two products of the items' features with what they send and take back; the pairs and the names; the
 * rest — the values' products, the penalty. Told in the log of the fitting.
 *
 * The making of the portions is told because it is no step's: of ficbook's languages a portion is made at every walk of
 * the descent and takes one step, and what it costs is seen nowhere else (owner, 2026-12-12).
 */
internal class FitTiming {
    var rounds = 0
    var portions = 0
    var making = 0L
    var moves = 0L
    var features = 0L
    var pairs = 0L
    var rest = 0L

    /** As the log tells it, in milliseconds. */
    fun told(): String =
        ("%d steps over %d portions made in %d ms: the moves %d ms, the items' features %d ms, the pairs and names " +
                "%d ms, the rest %d ms")
            .format(
                rounds,
                portions,
                making / NANOS_IN_MILLI,
                moves / NANOS_IN_MILLI,
                features / NANOS_IN_MILLI,
                pairs / NANOS_IN_MILLI,
                rest / NANOS_IN_MILLI,
            )

    private companion object {
        /** The nanoseconds of a millisecond: the log tells the times in milliseconds. */
        const val NANOS_IN_MILLI = 1_000_000L
    }
}
