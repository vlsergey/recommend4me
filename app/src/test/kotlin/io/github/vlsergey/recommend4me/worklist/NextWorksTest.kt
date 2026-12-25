package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * THE WORKS A TASK TAKES NEXT ([NextWorks.next]): those its stage did longest ago first — those it never did before
 * every other —, of one date by their keys, a portion at a time.
 */
class NextWorksTest {
    private fun row(id: Long) =
        ListRow(
            key = ItemKey("site", id),
            work = ItemKey("site", id),
            rank = 0,
            linked = false,
            updatedAt = Instant.ofEpochMilli(1_700_000_000_000),
            firstSeenAt = Instant.ofEpochMilli(1_600_000_000_000),
            values = RowValues(null, null, null, null),
            facets = emptyMap(),
            numbers = emptyMap(),
            title = "$id",
        )

    private fun ListIndex.next(n: Int = 10) = NextWorks.next(this, StageDue.every(STAGE), n).map { it.key.id }

    @Test
    fun `grade and interest share completed rows with the date order across ties and zero scores`() {
        temporaryIndex { index ->
            val items = (1L..6L).map(::row)
            val sources = listOf("site")
            val required = StageDue.requiredKey(STAGE, sources.single())
            fun key(id: Long) = ItemKey("site", id)
            fun scores(grade: Double, chance: Double, shown: Double = chance) =
                RowValues(null, grade, shown, null, modelInterest = chance, interestMarked = shown != chance)
            index.replace(items)
            index.setValues(
                mapOf(
                    key(1) to scores(9.5, 0.99),
                    key(2) to scores(9.5, 0.1),
                    key(3) to scores(9.5, 0.2),
                    key(4) to scores(2.5, 0.95, shown = 0.0),
                    key(5) to scores(0.0, 0.0),
                )
            )
            STAGE.done(index, items.map { it.key }, Instant.ofEpochSecond(100))
            index.stages.changed(required, Instant.ofEpochSecond(200))
            index.commit()
            fun take(order: PredictionOrder, n: Int, anchor: String?, vararg ids: Long): String? {
                val batch = order.next(index, sources, n, anchor)
                assertEquals(ids.map(::key), batch.taken.keys)
                STAGE.done(index, batch.taken.keys, batch.taken.at)
                index.commit()
                return batch.next
            }
            val grade = take(PredictionOrder.GRADE, 2, null, 1, 3)
            assertEquals("9.5", grade)
            // The grade fell below its previous boundary. Both model predictions were refreshed together.
            index.setValues(mapOf(key(1) to scores(0.5, 0.99)))
            index.commit()
            val interest = take(PredictionOrder.INTEREST, 1, null, 4)
            assertEquals(0.95, interest?.toDouble())
            assertEquals("9.5", take(PredictionOrder.GRADE, 1, grade, 2))
            assertEquals(null, take(PredictionOrder.INTEREST, 1, interest, 5))
            assertEquals(listOf(key(6)), NextWorks.next(index, StageDue.of(index, STAGE, sources), 10).map { it.key })
            // A replacement model starts at the highest predictions again, including previously completed rows.
            index.stages.changed(required, Instant.now().plusSeconds(1))
            index.commit()
            assertEquals("9.5", take(PredictionOrder.GRADE, 1, null, 3))
        }
    }

    @Test
    fun `the current date stops at the first deferred work even in the last portion`() {
        val first = TakenWork(ItemKey("site", 1L), emptySet(), null)
        val older = TakenWork(ItemKey("site", 2L), emptySet(), Instant.ofEpochSecond(100))
        val newer = TakenWork(ItemKey("site", 3L), emptySet(), Instant.ofEpochSecond(200))
        val works = listOf(first, older, newer)
        val at = Instant.ofEpochSecond(300)
        val last = TakenPortion(works, at, more = false)
        assertEquals(Instant.EPOCH, last.current(emptySet()))
        assertEquals(older.done, last.current(setOf(first.key, newer.key)))
        assertEquals(at, last.current(last.keys.toSet()))
        val partial = TakenPortion(works, at, more = true)
        assertEquals(older.done, partial.current(setOf(first.key)))
        assertEquals(newer.done, partial.current(partial.keys.toSet()))
    }

    @Test
    fun `a prediction waiting for fields keeps the catalogue average open until it is scored`() {
        temporaryIndex { index ->
            val fields = WorkStage.WORK_FIELD_FILLING
            val predictions = WorkStage.WORK_PREDICTING
            val work = row(1L)
            val keys = listOf(work.key)
            index.replace(listOf(work))
            fields.done(index, keys, Instant.ofEpochSecond(100))
            index.stages.changed(StageDue.requiredKey(fields, "site"), Instant.ofEpochSecond(200))
            index.commit()
            val due = StageDue.of(index, predictions, listOf("site"))
            assertTrue(NextWorks.next(index, due, 1).isEmpty())
            assertTrue(due.hasOutstanding(index))
            fields.done(index, keys, Instant.ofEpochSecond(300))
            assertEquals(keys, NextWorks.next(index, due, 1).map { it.key })
            predictions.done(index, keys, Instant.ofEpochSecond(400))
            assertFalse(due.hasOutstanding(index))
        }
    }

    @Test
    fun `only a write of a work that still needs fields wakes a deferred computation`() {
        temporaryIndex { index ->
            val stage = WorkStage.WORK_FIELD_FILLING
            val ready = row(1L)
            val deferred = row(2L)
            index.replace(listOf(ready, deferred))
            stage.done(index, listOf(ready.key), Instant.ofEpochSecond(300))
            index.commit()
            val due = StageDue.of(index, stage, listOf("site"))
            assertFalse(NextWorks.anyAmong(index, due, listOf(ready.key)))
            assertTrue(NextWorks.anyAmong(index, due, listOf(ready.key, deferred.key)))
            stage.done(index, listOf(deferred.key), Instant.ofEpochSecond(301))
            assertFalse(NextWorks.anyAmong(index, due, listOf(deferred.key)))
        }
    }

    @Test
    fun `the works taken the ones the stage did longest ago first, those it never did before every other`() {
        temporaryIndex { index ->
            index.replace((1L..5L).map(::row))
            STAGE.done(index, listOf(ItemKey("site", 1L)), Instant.ofEpochSecond(300L))
            STAGE.done(index, listOf(ItemKey("site", 3L)), Instant.ofEpochSecond(100L))
            STAGE.done(index, listOf(ItemKey("site", 5L)), Instant.ofEpochSecond(200L))
            index.commit()
            assertEquals(listOf(2L, 4L, 3L, 5L, 1L), index.next())
            // A portion at a time
            assertEquals(listOf(2L, 4L), index.next(n = 2))
        }
    }

    private companion object {
        val STAGE = WorkStage.WORK_PREDICTING
    }
}
