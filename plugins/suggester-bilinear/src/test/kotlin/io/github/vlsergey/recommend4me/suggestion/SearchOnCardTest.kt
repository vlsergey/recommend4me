package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.defaultModelsDir
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * The vectors of a search on the card ([SearchOnCard]) against those in the main memory ([SearchInMemory]): of the same
 * point and gradient of the same slots, every operation the search takes of them gives the same numbers — within the
 * digits a float tells of sums taken in another order on the card.
 */
class SearchOnCardTest {

    /** The pieces of a model, as [EnsemblePoint.sizes] has them: of no meaning here but their lengths. */
    private val sizes = intArrayOf(48, 32, 80, 5, Bilinear.PAIR)

    private val slots = 3

    @Test
    fun `the vectors of the searches on the card do of a slot's point what those in memory do`() {
        val dir = Onnx(defaultModelsDir(), gpu = true).cudaLibraries()
        assumeTrue(dir != null, "no CUDA libraries")
        val cublas = Cublas.open(dir!!)
        assumeTrue(cublas != null, "no cuBLAS to run on")
        val kernels = SearchKernels.of(cublas!!)
        assumeTrue(kernels != null, "no kernels of the moves to run")
        val size = sizes.sum()
        val inMemory = Sides()
        val onCard = Sides()
        CardRoom(cublas).use { room ->
            val point = sizes.map { room.floats(slots.toLong() * it) }
            val gradient = sizes.map { room.floats(slots.toLong() * it) }
            point.forEachIndexed { q, piece -> piece.upload(onCard.point[q], 0, 0, slots * sizes[q]) }
            gradient.forEachIndexed { q, piece -> piece.upload(onCard.gradient[q], 0, 0, slots * sizes[q]) }
            val slotsOnCard = SlotsOnCard(point, gradient, sizes)
            SearchInMemory(size, inMemory.pieces(inMemory.point), inMemory.pieces(inMemory.gradient)).use { memory ->
                SearchOnCard(cublas, kernels!!, slotsOnCard, onCard.pieces(onCard.point)).use { card ->
                    // Two rounds: the searches of the penalty after the first have the vectors of the first again
                    for (round in 1..2) {
                        val told = walked(memory)
                        val there = walked(card)
                        told.forEachIndexed { k, number ->
                            assertTrue(near(number, there[k]), "round $round, the number $k is ${there[k]} for $number")
                        }
                    }
                    for (slot in 0 until slots) card.brought(slot)
                }
            }
        }
        for (q in sizes.indices) {
            val told = inMemory.point[q].toArray()
            val there = onCard.point[q].toArray()
            told.forEachIndexed { k, number ->
                assertTrue(near(number, there[k]), "the point's piece $q, number $k, is ${there[k]} for $number")
            }
        }
    }

    /**
     * Every operation of a search taken of the [space]'s vectors, of every slot: the dots they give, in their order —
     * the point of a slot left written as the search leaves it.
     */
    private fun <V : SearchVector<V, S>, S : SearchScalar> walked(space: SearchSpace<V, S>): List<Float> = space.round {
        val told = mutableListOf<Float>()
        val random = Random(11)
        for (slot in 0 until slots) {
            val x = space.vector()
            val g = space.vector()
            val d = space.vector()
            // As a search of a model takes them: every vector of its own, the ring of its remembered steps among them
            repeat(ModelSearch.VECTORS - USED) { space.vector() }
            x.readPoint(slot)
            g.readGradient(slot)
            told += x.dot(g)
            d.copyFrom(g)
            d.add(-0.5f, x)
            told += d.dot(d)
            d.scale(-2f)
            told += x.dot(d)
            x.put(FloatArray(space.size) { random.nextGaussian().toFloat() })
            told += x.dot(d)
            x.add(0.25f, d)
            told += x.dot(x)
            // The numbers of the recursion, where the vectors are: made by a dot there, read by what follows there —
            // seen only through the vectors they move
            val rho = space.scalar()
            val alpha = space.scalar()
            val beta = space.scalar()
            rho.set(0.75f)
            x.dotInto(g, times = rho, into = alpha)
            d.addTimes(alpha, null, -1f, g)
            told += d.dot(d)
            g.dotInto(d, times = rho, into = beta)
            d.addTimes(alpha, beta, 1f, x)
            told += d.dot(d)
            x.dotInto(x, times = null, into = beta)
            d.scaleByRatio(alpha, beta)
            told += d.dot(d)
            x.writePoint(slot)
        }
        told
    }

    /** Whether [told] and [there] are the same within the digits a float tells of a sum taken in another order. */
    private fun near(told: Float, there: Float) = abs(told - there) <= SIXTEEN_BITS * max(1f, abs(told))

    /** The point and the gradient of every slot, piece by piece: one set of them, of random numbers. */
    private inner class Sides {
        private val random = Random(7)
        val point = sizes.map { pieceOf(it) }
        val gradient = sizes.map { pieceOf(it) }

        /** The pieces of every slot over the [of] pieces of them all. */
        fun pieces(of: List<Floats>) =
            Array(slots) { slot -> Pieces(of.toTypedArray(), IntArray(sizes.size) { slot * sizes[it] }, sizes) }

        private fun pieceOf(n: Int) =
            Floats(slots * n).also { f -> for (k in 0 until slots * n) f[k] = random.nextGaussian().toFloat() }
    }

    private companion object {
        /** What a float of sixteen bits tells: the card's sums are taken in another order than the processor's. */
        const val SIXTEEN_BITS = 1e-3f

        /**
         * The vectors of a search this walk uses of the [ModelSearch.VECTORS] it takes: the point, its gradient, the
         * direction.
         */
        const val USED = 3
    }
}
