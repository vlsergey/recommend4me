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
