package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.task.KeyedKind
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * A WORK OPENED IS SCORED ON THE SPOT, ITS PREDICTION WRITTEN TO THE LIST BY THE ONE WORK OF THE WRITING: the works the
 * user opens wait as keys of that one work of the queue, never a work of the queue each (owner, 2026-11-30: "not a task
 * of a particular work added to the queue"), and are written together once it runs.
 */
class WorkOpenedTest : TwoSitesTestBase() {

    @Test
    fun `works opened wait as keys of the one writing of their type, written together`() {
        (1..8).forEach { k ->
            alpha("wo$k|Opened $k|${if (k % 2 == 0) "sea" else "land"}|A tale $k||")
            gradesController.rateItem("alpha", idOf("alpha", "wo$k"), RatingRequest(if (k % 2 == 0) 5 else 1))
        }
        model.trainModel("books")
        background.run()

        val opened = listOf(idOf("alpha", "wo1"), idOf("alpha", "wo2"), idOf("alpha", "wo3"))
        opened.forEach { items.getItem("alpha", it) }
        val writing = tasks.planned.filter { it.work.kind == KeyedKind.WRITE_WORK_VALUES }
        assertEquals(1, writing.size, "${writing.map { it.work }}")
        assertEquals("books", writing.single().work.type)
        assertTrue(tasks.keys.wanted(writing.single().work).containsAll(opened.map { "alpha/$it" }))

        background.run()
        assertTrue(tasks.planned.none { it.work.kind == KeyedKind.WRITE_WORK_VALUES })
        assertTrue(tasks.keys.wanted(writing.single().work).isEmpty(), "every key written")
        (1..8).forEach { gradesController.unrateItem("alpha", idOf("alpha", "wo$it"), null) }
    }
}
