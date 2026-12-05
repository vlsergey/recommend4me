package io.github.vlsergey.recommend4me.suggestion

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * THE PENALTY KEPT OF THOSE HELD OUT ALIKE ([PenaltyChoice.kept]): of the penalties within a standard error of the
 * best, the last one fitted stays; of none such, the strongest, its two parts summed — and of two of one sum, the one
 * of the stronger shared part.
 */
class PenaltyChoiceTest {
    @Test
    fun `of two penalties of one strength held out alike the one of the stronger shared part is kept`() {
        val held =
            mapOf(
                Penalty(-2, 0) to held(0.40),
                Penalty(0, -2) to held(0.40),
                Penalty(-3, -3) to held(0.40),
            )
        assertEquals(Penalty(0, -2), PenaltyChoice.kept(held, null))
        assertEquals(Penalty(-3, -3), PenaltyChoice.kept(held, Penalty(-3, -3)))
    }

    /** Losses held out of a mean [mean] and a standard error of a few hundredths. */
    private fun held(mean: Double) =
        Bilinear.Held().apply {
            add(1.0, mean - SPREAD)
            add(1.0, mean + SPREAD)
        }

    private companion object {
        const val SPREAD = 0.05
    }
}
