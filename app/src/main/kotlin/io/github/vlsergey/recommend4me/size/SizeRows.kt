package io.github.vlsergey.recommend4me.size

import java.util.stream.IntStream

/**
 * The examples of the words to a character as rows of features, flat: every example's features one after another
 * ([ids], the [offsets] of each example's first and of the end) with their [values] — 1 of a feature a work has, a
 * share of a length of the words —, its logarithm of the ratio ([y]) and the characters it is of ([chars]); of
 * [features] numbers the first of which, the mean, every example has besides, of 1.
 */
internal class SizeRows(examples: List<SizeExample>, val features: Int) {
    val count = examples.size
    val offsets = IntArray(count + 1)
    val ids: IntArray
    val values: DoubleArray
    val y = DoubleArray(count) { examples[it].logRatio }
    val chars = DoubleArray(count) { examples[it].chars }

    init {
        examples.forEachIndexed { i, e -> offsets[i + 1] = offsets[i] + e.features.size }
        ids = IntArray(offsets[count])
        values = DoubleArray(offsets[count]) { 1.0 }
        examples.forEachIndexed { i, e ->
            e.features.copyInto(ids, offsets[i])
            e.values?.copyInto(values, offsets[i])
        }
    }

    /**
     * Of every feature, the weights of the examples times its values' squares summed — of the mean, every example's —
     * by [weights].
     */
    fun diagonal(weights: DoubleArray): DoubleArray = scattered(squared = true) { i -> weights[i] }

    /** Aᵀ W y: of every feature, the weighted logarithms of the examples times its values summed, by [weights]. */
    fun right(weights: DoubleArray): DoubleArray = scattered { i -> weights[i] * y[i] }

    /**
     * Of every feature, [value] of every example that has it times its value — its square, of [squared] — summed; of
     * the mean, [value] of every example: in parallel.
     */
    fun scattered(squared: Boolean = false, value: (Int) -> Double): DoubleArray {
        val parts =
            IntStream.range(0, PARTS)
                .parallel()
                .mapToObj { part ->
                    val out = DoubleArray(features)
                    for (i in part * count / PARTS until (part + 1) * count / PARTS) {
                        val v = value(i)
                        if (v == 0.0) continue
                        out[0] += v
                        for (k in offsets[i] until offsets[i + 1]) out[ids[k]] +=
                            v * (if (squared) values[k] * values[k] else values[k])
                    }
                    out
                }
                .toList()
        return DoubleArray(features) { f -> parts.sumOf { it[f] } }
    }

    /** The example [i]'s product with [x]: the mean's and its every feature's times its value. */
    fun dot(i: Int, x: DoubleArray): Double {
        var sum = x[0]
        for (k in offsets[i] until offsets[i + 1]) sum += x[ids[k]] * values[k]
        return sum
    }

    companion object {
        /** The parts the examples are summed in, side by side. */
        private val PARTS = Runtime.getRuntime().availableProcessors()
    }
}
