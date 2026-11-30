package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.RatingRequest
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Test

/**
 * THE CARD OF A WORK OPENED IS PREPARED WITH NO WRITE (owner, 2026-11-30: "without a write to the database at all — let
 * the standard work of scoring write it"): its prediction made on the spot by the models kept and shown, nothing
 * planned in the queue by the opening.
 */
class WorkOpenedTest : TwoSitesTestBase() {

    @Test
    fun `a work opened shows its prediction made on the spot, and plans nothing`() {
        (1..8).forEach { k ->
            alpha("wo$k|Opened $k|${if (k % 2 == 0) "sea" else "land"}|A tale $k||")
            gradesController.rateItem("alpha", idOf("alpha", "wo$k"), RatingRequest(if (k % 2 == 0) 5 else 1))
        }
        alpha("wox|Unopened|sea|A tale of the sea||")
        model.trainModel("books")
        background.run()

        val before = tasks.planned.map { it.work }
        val card = items.getItem("alpha", idOf("alpha", "wox")).body!!
        assertNotNull(card.summary.prediction, "the card's prediction made on the spot")
        assertEquals(before, tasks.planned.map { it.work }, "the opening planned nothing")
        (1..8).forEach { gradesController.unrateItem("alpha", idOf("alpha", "wo$it"), null) }
    }
}
