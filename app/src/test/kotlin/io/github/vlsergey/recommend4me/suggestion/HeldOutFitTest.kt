package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class HeldOutFitTest {
    /**
     * Of columns that tell one another — a value's log-odds by the curves told by whether the site names it, every
     * score of its answers where the curves are flat — the information with no penalty is singular: the parameters
     * still numbers of the scale of the log-odds (2026-12-04: of ficbook's characters twenty values' came to 1e300 or
     * NaN, and every work's card failed).
     */
    @Test
    fun `columns that tell one another are fitted to numbers`() {
        val random = Random(1)
        for (n in listOf(4, 7, 12, 30, 60)) for (k in 0 until FITS) {
            val named = DoubleArray(n) { if (random.nextBoolean()) 1.0 else 0.0 }
            // Every fifth the log-odds the site's naming itself, the columns alike to the last digit
            val (low, high) =
                if (k % 5 == 0) 0.0 to 1.0 else random.nextDouble(-8.0, 0.0) to random.nextDouble(-2.0, 3.0)
            val jitter = if (k % 3 == 0) 0.0 else Math.ulp(1.0) * k
            val xs = DoubleArray(n) { (if (named[it] == 1.0) high else low) + jitter * it }
            val yes = BooleanArray(n) { random.nextDouble() < (if (named[it] == 1.0) 0.8 else 0.1) * (k % 2) }
            val beta = HeldOutFit.of(listOf(DoubleArray(n) { 1.0 }, xs, named), xs, yes)
            assertTrue(beta.all { it.isFinite() && abs(it) < BOUND }, "$n answers, fit $k: ${beta.toList()}")
        }
    }

    private companion object {
        const val FITS = 40

        /** Far beyond any log-odds a fit of a few answers is to come to. */
        const val BOUND = 1e4
    }
}
