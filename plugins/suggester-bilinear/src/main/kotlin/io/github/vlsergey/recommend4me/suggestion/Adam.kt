package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.Simd
import java.nio.ByteOrder
import java.util.stream.IntStream
import jdk.incubator.vector.FloatVector
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * THE MOVES OF EVERY MODEL'S POINT ([EnsemblePoint]) BY ITS GRADIENT, a step after another — Adam (Kingma and Ba):
 * every number moved by its slope's running mean over the root of its square's, so a weight of a feature few items have
 * moves as far as one of a feature of every item, and the noise of a portion's gradient against the whole's averages
 * out over the steps. The two running means, of every number of every model, kept beside the point for the fitting.
 */
internal class Adam(
    private val at: EnsemblePoint,
    /**
     * The weights of the items' features kept on the card for the whole descent ([WeightsOnCard]): their move is a
     * kernel there, of every number of every model at once, and their running means are kept there — of ficbook's
     * languages they are 145 million numbers of forty models, and the processor's memory's band was what every step
     * waited for. The other pieces of a point are moved here whatever this is.
     */
    private val onCard: WeightsOnCard?,
) {
    /** The pieces of a point this moves: every one, or every one but the weights of the items' features. */
    private val pieces = (if (onCard == null) 0 else 1) until at.point.size

    private val first = pieces.map { Floats(at.point[it].count) }
    private val second = pieces.map { Floats(at.point[it].count) }
    private var steps = 0

    /**
     * Every model moved by the gradient at its point, by the [rate]: a model whose loss of [losses] is no number a
     * float holds — a point past where the function is — stays where it is.
     */
    fun step(losses: FloatArray, rate: Float) {
        steps++
        val firstBias = 1 - BETA1.pow(steps)
        val secondBias = 1 - BETA2.pow(steps)
        // The rate with both means' starting bias taken out, as Adam's
        val size = (rate * sqrt(secondBias) / firstBias).toFloat()
        IntStream.range(0, at.count).parallel().forEach { model ->
            if (!losses[model].isFinite()) return@forEach
            pieces.forEachIndexed { k, q ->
                val n = at.sizes[q]
                move(at.point[q], at.gradient[q], first[k], second[k], model * n, n, size)
            }
        }
        onCard?.move(losses, size, BETA1.toFloat(), BETA2.toFloat(), EPSILON)
    }

    /** [n] numbers of [x] from [from] moved by their slopes [g], their running means [m] and [v] with them. */
    private fun move(x: Floats, g: Floats, m: Floats, v: Floats, from: Int, n: Int, size: Float) {
        val b1 = BETA1.toFloat()
        val b2 = BETA2.toFloat()
        var k = from
        if (Simd.on) {
            val sp = FloatVector.SPECIES_PREFERRED
            val order = ByteOrder.nativeOrder()
            val end = from + sp.loopBound(n)
            // Keep each FP32 operation in the same order as the tail, including the two products of the slope.
            while (k < end) {
                val at = k.toLong() * Float.SIZE_BYTES
                val slope = FloatVector.fromMemorySegment(sp, g.seg, at, order)
                val mean = FloatVector.fromMemorySegment(sp, m.seg, at, order).mul(b1).add(slope.mul(1 - b1))
                val square =
                    FloatVector.fromMemorySegment(sp, v.seg, at, order).mul(b2).add(slope.mul(1 - b2).mul(slope))
                mean.intoMemorySegment(m.seg, at, order)
                square.intoMemorySegment(v.seg, at, order)
                val delta = mean.mul(size).div(square.sqrt().add(EPSILON))
                FloatVector.fromMemorySegment(sp, x.seg, at, order).sub(delta).intoMemorySegment(x.seg, at, order)
                k += sp.length()
            }
        }
        while (k < from + n) {
            val slope = g[k]
            val mean = b1 * m[k] + (1 - b1) * slope
            val square = b2 * v[k] + (1 - b2) * slope * slope
            m[k] = mean
            v[k] = square
            x[k] = x[k] - size * mean / (sqrt(square) + EPSILON)
            k++
        }
    }

    private companion object {
        /** How fast the running means forget: Adam's own, of the slope and of its square. */
        const val BETA1 = 0.9
        const val BETA2 = 0.999

        /** Added to a root of no square: no number moved by a division by nought. */
        const val EPSILON = 1e-8f
    }
}
