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
 * The moves of the weights of the items' features on the card ([WeightsOnCard], of a descent that keeps them there)
 * against those in the main memory ([Adam]): of the same point and the same slopes, step after step at the same rates,
 * the weights come out the same — within the digits a float tells, the two means being made in another order there. A
 * model whose loss is no number a float holds moves in neither.
 */
class WeightsOnCardTest {
    /** Three models of rank 2 over 25 features of an item: the weights of a model 50 numbers. */
    private val count = 3
    private val rank = 2
    private val features = 25
    private val numbers = rank * features

    @Test
    fun `the moves of the weights on the card are the moves in memory`() {
        val dir = Onnx(defaultModelsDir(), gpu = true).cudaLibraries()
        assumeTrue(dir != null, "no CUDA libraries")
        val cublas = Cublas.open(dir!!)
        assumeTrue(cublas != null, "no cuBLAS to run on")
        assumeTrue(FeatureKernels.of(cublas!!) != null, "no kernels of the items' features to run")
        val kept = WeightsOnCard.of(cublas, count, numbers.toLong())
        assumeTrue(kept != null, "no room on the card for the weights")
        kept!!.use { weights ->
            val random = Random(42)
            val inMemory = point()
            val onCard = point()
            val start = FloatArray(count * numbers) { random.nextFloat() - HALF }
            inMemory.aT.copy(Floats.of(start), 0, 0, start.size)
            onCard.aT.copy(Floats.of(start), 0, 0, start.size)
            weights.send(onCard.aT)
            // A loss of every model but the last, which is past where the function is: it moves in neither
            val losses = FloatArray(count) { if (it == count - 1) Float.NaN else 1f }
            val here = Adam(inMemory, null)
            val there = Adam(onCard, weights)
            repeat(STEPS) { step ->
                val slopes = FloatArray(count * numbers) { random.nextFloat() - HALF }
                inMemory.gA.copy(Floats.of(slopes), 0, 0, slopes.size)
                weights.slopes.upload(Floats.of(slopes), 0, 0, slopes.size)
                here.step(losses, RATE / (step + 1))
                there.step(losses, RATE / (step + 1))
            }
            weights.bring(onCard.aT)
            assertAlike(inMemory.aT, onCard.aT, start)
        }
    }

    /** The point of the models, of the sizes the weights of the items' features take 50 numbers of a model. */
    private fun point() = EnsemblePoint(count, rank, features, VALUE_WIDTH, VALUES)

    /** The weights [here] and [there] alike within the digits a float tells, and moved at all off their [start]. */
    private fun assertAlike(here: Floats, there: Floats, start: FloatArray) {
        var worst = 0f
        var moved = 0
        for (k in start.indices) {
            val a = here[k]
            val b = there[k]
            worst = max(worst, abs(a - b) / max(1e-3f, max(abs(a), abs(b))))
            if (abs(a - start[k]) > 0f) moved++
        }
        assertTrue(worst < APART, "the weights on the card are $worst off those in memory")
        // The two models of a loss moved, the one of none did not
        assertTrue(moved == (count - 1) * numbers, "$moved numbers moved of ${(count - 1) * numbers}")
    }

    private companion object {
        const val STEPS = 5
        const val RATE = 0.05f
        const val HALF = 0.5f
        const val VALUE_WIDTH = 3
        const val VALUES = 4

        /** How far apart the same weight may be of the two: the digits a float tells of a mean of another order. */
        const val APART = 1e-4f
    }
}
