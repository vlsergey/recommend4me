package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.defaultModelsDir
import java.util.Random
import kotlin.test.Test
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * THE MOVES OF THE SEARCHES MEASURED, on the card ([SearchOnCard]) against the main memory ([SearchInMemory]): a search
 * of every slot of a fitting's folds, of a model of a facet's shape, over a quadratic of a spread of curvatures — and
 * of every step only what the log of a fitting calls the moves is timed (the point proposed, the answer taken: the
 * two-loop recursion of L-BFGS over the ten remembered steps, its dots and axpys, the point and the gradient of the
 * slot read). The function itself, which stands here for the ensemble's product, is timed in none of it.
 *
 * A measure run by hand, BENCH_MOVES set: `gradlew :plugins:suggester-bilinear:test --tests "*SearchMovesBench*"
 * -PallTests`. BENCH_SHAPE is "big" — ficbook's pairings, a model of half a million numbers, the default — or "small",
 * a facet of fifteen values; BENCH_SLOTS the slots (5, the folds of a fitting), BENCH_STEPS the steps of a search at
 * most.
 */
class SearchMovesBench {

    @Test
    fun `the moves of the searches on the card against those in the main memory`() {
        assumeTrue(System.getenv("BENCH_MOVES") != null, "BENCH_MOVES asks for the measure")
        val shape = Shape.named(System.getenv("BENCH_SHAPE") ?: "big")
        val dir = Onnx(defaultModelsDir(), gpu = true).cudaLibraries()
        assumeTrue(dir != null, "no CUDA libraries")
        val cublas = Cublas.open(dir!!)
        assumeTrue(cublas != null, "no cuBLAS to run on")
        val kernels = SearchKernels.of(cublas!!)
        assumeTrue(kernels != null, "no kernels of the moves to run")
        println("BENCH ${shape.size} numbers of a model, ${shape.slots} slots, ${shape.steps} steps at most")
        val problem = Quadratic(shape)
        inMemory(shape, problem)
        onCard(cublas, kernels!!, shape, problem)
    }

    /** The searches in the main memory, the point and the gradient of a slot the pieces of the host's. */
    private fun inMemory(shape: Shape, problem: Quadratic) {
        val host = Host(shape)
        SearchInMemory(shape.size, host.points, host.gradients).use { space ->
            walk("the main memory", space, shape, problem) { slot ->
                val loss = problem.told(slot, host.read(host.points, slot), host.made)
                host.gradients[slot].write(host.made)
                loss
            }
        }
    }

    /** The searches on the card, the point and the gradient of every slot there ([SlotsOnCard]). */
    private fun onCard(cublas: Cublas, kernels: CudaKernels, shape: Shape, problem: Quadratic) {
        val host = Host(shape)
        CardRoom(cublas).use { room ->
            val point = shape.sizes.map { room.floats(shape.slots.toLong() * it) }
            val gradient = shape.sizes.map { room.floats(shape.slots.toLong() * it) }
            val slots = SlotsOnCard(point, gradient, shape.sizes)
            SearchOnCard(cublas, kernels, slots, host.points).use { space ->
                walk("the card", space, shape, problem) { slot ->
                    // What the ensemble's step does: the point of the card read, the gradient left there. Its own time
                    // is no part of the moves
                    slots.bringPoint(slot, host.points[slot])
                    val loss = problem.told(slot, host.read(host.points, slot), host.made)
                    host.gradients[slot].write(host.made)
                    gradient.forEachIndexed { q, piece ->
                        val n = shape.sizes[q]
                        piece.upload(host.gradient[q], slot * n, slot.toLong() * n, n)
                    }
                    loss
                }
            }
        }
    }

    /**
     * A search of every slot walked in the [space] till every one is done, the function of a slot's point told by [at]:
     * the steps, the milliseconds of the moves of them all and of one step told, with the losses reached.
     */
    private fun <V : SearchVector<V, S>, S : SearchScalar> walk(
        where: String,
        space: SearchSpace<V, S>,
        shape: Shape,
        problem: Quadratic,
        at: (Int) -> Float,
    ) = space.round {
        val searches =
            List(shape.slots) { slot -> ModelSearch(space, slot, shape.steps).also { it.begin(problem.start(slot)) } }
        val losses = FloatArray(shape.slots)
        var moves = 0L
        var steps = 0
        while (searches.any { !it.done }) {
            var began = System.nanoTime()
            space.holding { searches.forEach { it.propose() } }
            moves += System.nanoTime() - began
            for (slot in 0 until shape.slots) losses[slot] = at(slot)
            began = System.nanoTime()
            space.holding { searches.forEachIndexed { slot, s -> s.answer(losses[slot]) } }
            moves += System.nanoTime() - began
            steps++
        }
        println(
            "BENCH %s: %d steps, the moves %d ms, %.3f ms a step, the losses %s"
                .format(where, steps, moves / MILLI, moves / MILLI.toDouble() / steps, losses.joinToString(" "))
        )
    }

    /** The shape of what is measured: a model of a facet, over as many slots, searched as many steps at most. */
    private class Shape(dx: Int, dz: Int, m: Int, val slots: Int, val steps: Int) {
        /** The five pieces of a model's point, as a point of the ensemble has them ([TransposedLayout]). */
        val sizes = intArrayOf(RANK * dx, RANK * dz, RANK * m, m, Bilinear.PAIR)

        val size = sizes.sum()

        companion object {
            /** The rank of the models, as the suggester fits them ([BilinearSuggester.RANK]). */
            const val RANK = 16

            /** The shape [named], of the numbers of the facets of the log: ficbook's pairings, or a small facet. */
            fun named(named: String): Shape {
                val slots = System.getenv("BENCH_SLOTS")?.toInt() ?: 5
                val steps = System.getenv("BENCH_STEPS")?.toInt() ?: 300
                return when (named) {
                    "big" -> Shape(dx = 9613, dz = 2777, m = 17559, slots = slots, steps = steps)
                    "small" -> Shape(dx = 1235, dz = 300, m = 15, slots = slots, steps = steps)
                    else -> error("no shape $named")
                }
            }
        }
    }

    /**
     * A QUADRATIC OF A SPREAD OF CURVATURES, every slot its own minimum: ½ Σ aₖ (xₖ - cₖ)², whose gradient is aₖ (xₖ -
     * cₖ). The spread is what makes a search take its steps and fill its memory of ten, as a facet's loss does — a
     * quadratic of one curvature is reached in one step and measures nothing.
     */
    private class Quadratic(private val shape: Shape) {
        private val curvatures =
            FloatArray(shape.size) { LEAST + (1f - LEAST) * (it % SPREAD).toFloat() / SPREAD.toFloat() }

        private val minima =
            List(shape.slots) { slot ->
                Random(slot.toLong()).let { r -> FloatArray(shape.size) { r.nextGaussian().toFloat() } }
            }

        /** Where the search of a [slot] begins: away from its minimum. */
        fun start(slot: Int) = FloatArray(shape.size) { minima[slot][it] + AWAY }

        /** The function at [x] of the quadratic of the [slot], its gradient into [g]. */
        fun told(slot: Int, x: Floats, g: Floats): Float {
            val c = minima[slot]
            var loss = 0.0
            for (k in 0 until shape.size) {
                val off = x[k] - c[k]
                val a = curvatures[k]
                loss += HALF * a * off * off
                g[k] = a * off
            }
            return loss.toFloat()
        }

        private companion object {
            /** The least curvature of the spread, a hundredth of the greatest: the directions of a facet differ so. */
            const val LEAST = 0.01f

            /** Over how many numbers the curvatures run from the least to the greatest. */
            const val SPREAD = 97

            /** How far from its minimum a search begins. */
            const val AWAY = 2f

            const val HALF = 0.5
        }
    }

    /** The point and the gradient of every slot in the main memory, piece by piece. */
    private class Host(private val shape: Shape) {
        val point = shape.sizes.map { Floats(shape.slots * it) }
        val gradient = shape.sizes.map { Floats(shape.slots * it) }
        val points = pieces(point)
        val gradients = pieces(gradient)

        /** Where a slot's numbers are read as one vector. */
        val one = Floats(shape.size)

        /** Where a gradient is made before it is written back to the pieces. */
        val made = Floats(shape.size)

        /** The [of] of the [slot] read into [one]. */
        fun read(of: Array<Pieces>, slot: Int): Floats = one.also { of[slot].read(it) }

        private fun pieces(of: List<Floats>) =
            Array(shape.slots) { slot ->
                Pieces(of.toTypedArray(), IntArray(shape.sizes.size) { slot * shape.sizes[it] }, shape.sizes)
            }
    }

    private companion object {
        const val MILLI = 1_000_000L
    }
}
