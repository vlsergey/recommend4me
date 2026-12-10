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
 * The vectors and the numbers of the searches on the card ([SearchOnCard]) against those in the main memory
 * ([SearchInMemory]): of the same points and gradients of the same slots, every operation the searches take of them —
 * one launch of a kernel there of every slot of the round, a slot at a time here — leaves the same numbers, within the
 * digits a float tells of sums taken in another order on the card.
 */
class SearchOnCardTest {

    /** The pieces of a model, as [EnsemblePoint.sizes] has them: of no meaning here but their lengths. */
    private val sizes = intArrayOf(48, 32, 80, 5, Bilinear.PAIR)

    private val slots = 3

    @Test
    fun `the operations of the searches on the card do of the slots what those in memory do`() {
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
                    // Twice over: the searches of the penalty after the first have the same vectors again
                    for (round in 1..2) {
                        val told = walked(memory)
                        val there = walked(card)
                        told.forEachIndexed { k, number ->
                            assertTrue(near(number, there[k]), "round $round, the number $k is ${there[k]} for $number")
                        }
                    }
                    for (slot in 0 until slots) card.bring(slot)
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
     * Every operation of the searches taken of the [space]'s vectors, of every slot at once: the numbers they leave, in
     * their order — of different vectors and numbers a slot, as the ring of the remembered steps of a search stands at
     * a place of its own, and with a slot taking no part in some of them. The point of a slot is left written as a
     * search leaves it.
     */
    private fun walked(space: SearchSpace): List<Float> = Walk(space).told()

    /** Whether [told] and [there] are the same within the digits a float tells of a sum taken in another order. */
    private fun near(told: Float, there: Float) = abs(told - there) <= SIXTEEN_BITS * max(1f, abs(told))

    /** One walk over the operations of a [space], of the same numbers whichever space it is. */
    private inner class Walk(private val space: SearchSpace) {
        private val asked = Asked(slots)
        private val random = Random(11)
        private val numbers = mutableListOf<Float>()

        fun told(): List<Float> {
            every { asked.of(it, Searches.X) }
            space.movesPieces(asked, gradient = false, out = false)
            every { asked.of(it, Searches.G) }
            space.movesPieces(asked, gradient = true, out = false)
            every { asked.of(it, Searches.X, Searches.G, into = Searches.SY) }
            dotted(Searches.SY)
            // A point of its own put into every slot, and the ring of a slot filled at a place of its own
            for (slot in 0 until slots) space.put(slot, Searches.X, FloatArray(space.size) { gauss() })
            every { asked.of(it, Searches.STEPS + it, Searches.G) }
            space.adds(asked, 1f, keep = false)
            every { asked.of(it, Searches.STEPS + it, Searches.X) }
            space.adds(asked, -0.5f, keep = true)
            every { asked.of(it, Searches.STEPS + it, Searches.STEPS + it, into = Searches.GG) }
            dotted(Searches.GG)
            recursed()
            every { asked.of(it, Searches.X) }
            space.movesPieces(asked, gradient = false, out = true)
            return numbers
        }

        /**
         * The numbers of the recursion: made by a dot where the vectors are, read by the axpys and the scalings there.
         */
        private fun recursed() {
            for (slot in 0 until slots) {
                space.tell(slot, Searches.RHO + slot, 0.75f + slot)
                space.tell(slot, Searches.UNIT, 1f)
            }
            every { asked.of(it, Searches.X, Searches.G, Searches.RHO + it, Searches.ALPHA) }
            dotted(Searches.ALPHA)
            every { asked.of(it, Searches.D, Searches.STEPS + it) }
            space.adds(asked, 1f, keep = false)
            every { asked.of(it, Searches.D, Searches.G, Searches.ALPHA) }
            space.adds(asked, -1f, keep = true)
            every { asked.of(it, Searches.D, Searches.D, into = Searches.BETA) }
            dotted(Searches.BETA)
            // One slot takes no part: what the others leave is the same as if it never asked
            some { asked.of(it, Searches.G, Searches.D, Searches.RHO + it, Searches.GAMMA) }
            dotted(Searches.GAMMA)
            some { asked.of(it, Searches.D, Searches.X, Searches.ALPHA, Searches.GAMMA) }
            space.adds(asked, 1f, keep = true)
            every { asked.of(it, Searches.D, times = Searches.ALPHA, into = Searches.UNIT) }
            space.scalesByRatio(asked)
            every { asked.of(it, Searches.D, Searches.D, into = Searches.SLOPE) }
            dotted(Searches.SLOPE)
            every { asked.of(it, Searches.D, times = Searches.SLOPE, into = Searches.BETA) }
            space.scalesByRatio(asked)
            every { asked.of(it, Searches.G, Searches.D, into = Searches.SY) }
            dotted(Searches.SY)
        }

        /** The number [which] of every slot, as the processor reads them: one copy of them all. */
        private fun dotted(which: Int) {
            space.dots(asked)
            val told = space.numbers()
            for (slot in 0 until slots) numbers += told[slot * Searches.SCALARS + which]
        }

        private fun every(body: (Int) -> Unit) {
            asked.none()
            for (slot in 0 until slots) body(slot)
        }

        /** Every slot but the last: an operation no slot of a search done takes part in. */
        private fun some(body: (Int) -> Unit) {
            asked.none()
            for (slot in 0 until slots - 1) body(slot)
        }

        private fun gauss() = random.nextGaussian().toFloat()
    }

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
    }
}
