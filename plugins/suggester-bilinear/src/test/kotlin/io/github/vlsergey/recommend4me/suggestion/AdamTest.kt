package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class AdamTest {
    @Test
    fun `a vector and its tail take the same steps as individual weights and skip nonfinite losses`() {
        val point = EnsemblePoint(3, 3, 37, 23, 17)
        val adam = Adam(point, null)
        val random = Random(42)
        val x = point.aT
        val values = FloatArray(x.count) { random.nextFloat() - 0.5f }
        x.put(values, 0, 0, x.count)
        val mean = FloatArray(x.count)
        val square = FloatArray(x.count)
        val width = point.sizes[0]
        for (step in 1..6) {
            val gradients = FloatArray(x.count) { if (it % 5 == 0) 0f else random.nextFloat() - 0.5f }
            point.gA.put(gradients, 0, 0, x.count)
            val losses = floatArrayOf(1f, if (step % 2 == 0) 1f else Float.NaN, 1f)
            val rate = 0.02f / step
            adam.step(losses, rate)
            val size = (rate * sqrt(1 - 0.999.pow(step)) / (1 - 0.9.pow(step))).toFloat()
            for (i in values.indices) {
                if (losses[i / width].isFinite()) {
                    val g = gradients[i]
                    mean[i] = 0.9f * mean[i] + (1 - 0.9f) * g
                    square[i] = 0.999f * square[i] + (1 - 0.999f) * g * g
                    values[i] -= size * mean[i] / (sqrt(square[i]) + 1e-8f)
                }
                assertEquals(values[i], x[i], 1e-7f, "step $step, weight $i")
            }
        }
    }
}
