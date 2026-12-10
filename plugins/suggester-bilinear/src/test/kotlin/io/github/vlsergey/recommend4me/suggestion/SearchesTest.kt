package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Floats
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * THE SEARCHES OF A ROUND ([Searches]) IN THE MAIN MEMORY, OF A GRADIENT TOLD AS THE ENSEMBLE TELLS IT: the loss and
 * the gradient of a model are made of products on the card, in the digits a float of sixteen bits holds (AGENTS.md,
 * "the speed of a computation before its last digits"), so the gradient a search is told is not quite the gradient of
 * the loss it is told — and of a model whose curvatures are a thousandfold apart, as a facet's are, a direction the
 * remembered steps give can come out no descent at all. The searches hold: such a direction is given up, the history
 * forgotten and the gradient followed, and every slot still reaches the minimum.
 *
 * Of the minimum itself: every slot searches a quadratic of a spread of curvatures from a start of its own, and the
 * value it is left at is weighed against the value it began with.
 */
class SearchesTest {

    @Test
    fun `every search reaches the minimum of a gradient told in the digits the card gives`() {
        val problem = Spread(slots = 3, size = 2000)
        val space = SearchInMemory(problem.size, problem.points, problem.gradients)
        val searches = Searches(space, STEPS)
        searches.begin(List(problem.slots) { problem.start(it) })
        val losses = FloatArray(problem.slots)
        val began = FloatArray(problem.slots)
        var rounds = 0
        space.use {
            while (!searches.allDone) {
                searches.propose()
                for (slot in 0 until problem.slots) {
                    losses[slot] = problem.told(slot)
                    if (rounds == 0) began[slot] = losses[slot]
                }
                searches.answer(losses)
                rounds++
            }
            searches.propose()
        }
        // Every round is a point tried: a step of a search, or a step of it searched back (Armijo)
        assertTrue(rounds > 2, "the searches took $rounds rounds")
        for (slot in 0 until problem.slots) {
            val fell = began[slot] / losses[slot]
            assertTrue(losses[slot] >= 0f, "the slot $slot was left at ${losses[slot]}")
            assertTrue(fell > FELL, "the slot $slot fell from ${began[slot]} to ${losses[slot]} alone")
            assertTrue(problem.near(slot), "the slot $slot was left away from the minimum")
        }
    }

    /**
     * A quadratic of a spread of curvatures a slot — ½ Σ aₖ (xₖ − cₖ)², the same weights of every slot and a minimum of
     * its own — whose gradient is told in the digits of a float of sixteen bits, as the products of the card leave it.
     */
    private class Spread(val slots: Int, val size: Int) {
        /** The pieces of a model, as a point of the ensemble has them: of no meaning here but their lengths. */
        private val sizes = intArrayOf(size / 2, size / 4, size / 8, size / 8 - PAIR, PAIR)

        private val random = Random(5)

        /** The curvature of every number: a thousandfold apart, as a facet's own weights and biases are. */
        private val weights = FloatArray(size) { LEAST * SPREAD.toFloat().pow(it.toFloat() / size) }

        /** Where the minimum of every slot is. */
        private val minima = Array(slots) { FloatArray(size) { random.nextGaussian().toFloat() } }

        private val pointPieces = sizes.map { Floats(slots * it) }
        private val gradPieces = sizes.map { Floats(slots * it) }

        val points = Array(slots) { slot -> piecesOf(pointPieces, slot) }
        val gradients = Array(slots) { slot -> piecesOf(gradPieces, slot) }

        /** The numbers of the point of the [slot] and of its gradient, read and written piece by piece. */
        private val point = Floats(size)
        private val grad = Floats(size)

        /** The start of the [slot]: away from its minimum by one in every number. */
        fun start(slot: Int) = FloatArray(size) { minima[slot][it] + AWAY }

        /** The loss of the [slot] at the point it proposed, its gradient left where the ensemble leaves it. */
        fun told(slot: Int): Float {
            points[slot].read(point)
            var loss = 0f
            for (k in 0 until size) {
                val off = point[k] - minima[slot][k]
                loss += 0.5f * weights[k] * off * off
                // The gradient as the card's products leave it: the digits of a float of sixteen bits
                grad[k] = Float.fromBits((weights[k] * off).toRawBits() and SIXTEEN_BITS)
            }
            gradients[slot].write(grad)
            return loss
        }

        /** Whether the [slot] was left within a tenth of one of its minimum, in every number of its point. */
        fun near(slot: Int): Boolean {
            points[slot].read(point)
            return (0 until size).all { abs(point[it] - minima[slot][it]) < NEAR }
        }

        private fun piecesOf(of: List<Floats>, slot: Int) =
            Pieces(of.toTypedArray(), IntArray(sizes.size) { slot * sizes[it] }, sizes)

        private fun Float.pow(of: Float) = Math.pow(this.toDouble(), of.toDouble()).toFloat()

        private companion object {
            const val PAIR = Bilinear.PAIR
            const val LEAST = 0.01f
            const val SPREAD = 1000
            const val AWAY = 1f
            const val NEAR = 0.1f

            /** What a float of sixteen bits holds: the digits below them are none of the card's products. */
            const val SIXTEEN_BITS = -0x10000
        }
    }

    private companion object {
        /** The steps of a search at most, as the fitting allows ([WholeSearch]). */
        const val STEPS = 300

        /** How much the value is to fall of the value it began at: the minimum itself is nought. */
        const val FELL = 100f
    }
}
