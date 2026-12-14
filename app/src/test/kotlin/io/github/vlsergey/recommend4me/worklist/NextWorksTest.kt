package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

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
            values = RowValues(false, null, null, null),
            facets = emptyMap(),
            numbers = emptyMap(),
            title = "$id",
        )

    private fun ListIndex.next(n: Int = 10) =
        NextWorks.next(this, WorkScope.OTHER, StageDue.every(STAGE), n).map { it.key.id }

    @Test
    fun `the works taken the ones the stage did longest ago first, those it never did before every other`() {
        temporaryIndex { index ->
            index.replace((1L..5L).map(::row))
            STAGE.done(index, listOf(ItemKey("site", 1L)), 300L)
            STAGE.done(index, listOf(ItemKey("site", 3L)), 100L)
            STAGE.done(index, listOf(ItemKey("site", 5L)), 200L)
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
