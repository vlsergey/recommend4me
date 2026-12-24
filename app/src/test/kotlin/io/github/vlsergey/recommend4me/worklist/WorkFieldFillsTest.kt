package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.interest.Interest
import io.github.vlsergey.recommend4me.interest.InterestMark
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.model.Predicted
import io.github.vlsergey.recommend4me.rating.Rating
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.context.ApplicationEventPublisher

class WorkFieldFillsTest {
    private val stage = WorkStage.WORK_FIELD_FILLING
    private val first = Instant.ofEpochSecond(11)
    private val takenAt = Instant.ofEpochSecond(33, 123456789)
    private val storedAt = Instant.ofEpochSecond(33, 123456000)
    private val keys = listOf(ItemKey("site", 1), ItemKey("site", 2))

    private fun values(grade: Boolean = false, level: Int? = null, answered: Boolean = false) =
        RowValues.of(
            if (grade) listOf(Rating(1, "v", 5, first, true)) else null,
            Predicted(5.0, 0.5),
            level?.let { InterestMark(1, it, first) },
            0.5,
            answered,
        )

    @Test
    fun `a listener reads the new stage date and each category once even with two overlapping rows`() {
        temporaryIndex { index ->
            val events = mutableListOf<Any>()
            val fills = WorkFieldFills()
            val rows = keys.map { key ->
                val values = values(true, Interest.NEUTRAL, true)
                fills.written(values)
                ListRow(key, key, 0, false, first, first, values, emptyMap(), emptyMap(), "title")
            }
            index.replace(rows)
            stage.done(index, keys, takenAt)
            val listener = ApplicationEventPublisher { event ->
                val dates = index.searching { it.select(stage.column).from(ITEM).fetch(stage.column) }
                assertEquals(listOf(storedAt, storedAt), dates)
                events.add(event)
            }
            fills.commit(index, listener, keys.size)
            assertEquals(
                listOf(
                    AnsweredWorkFieldFillEvent,
                    InterestMarkedWorkFieldFillEvent,
                    RatedWorkFieldFillEvent,
                    WorkFieldFillEvent,
                ),
                events,
            )
            index.updateMarks { keys.associateWith { values() } }
            index.setValues(keys.associateWith { values() })
            index.commit()
            assertEquals(
                listOf(true, true),
                index.searching { it.select(ITEM.FIELDS_SET).from(ITEM).fetch(ITEM.FIELDS_SET) },
            )
        }
    }

    @Test
    fun `explicit interest of any level, grade and field answers are independent of predicted interest`() {
        temporaryIndex { index ->
            fun emitted(values: RowValues): List<Any> {
                val events = mutableListOf<Any>()
                val fills = WorkFieldFills()
                fills.written(values)
                fills.commit(index, { events.add(it) }, completed = 1)
                return events
            }
            val general = WorkFieldFillEvent
            assertEquals(listOf<Any>(general), emitted(values()))
            assertEquals(listOf(AnsweredWorkFieldFillEvent, general), emitted(values(answered = true)))
            assertEquals(listOf(RatedWorkFieldFillEvent, general), emitted(values(grade = true)))
            Interest.LEVELS.forEach { level ->
                assertEquals(listOf(InterestMarkedWorkFieldFillEvent, general), emitted(values(level = level)))
            }
        }
    }

    @Test
    fun `a partial commit wakes text statistics while the next field work is still due`() {
        temporaryIndex { index ->
            index.replace(
                keys.map { ListRow(it, it, 0, false, first, first, values(), emptyMap(), emptyMap(), "title") }
            )
            stage.done(index, keys, first)
            index.stages.changed(StageDue.requiredKey(stage, "site"), Instant.ofEpochSecond(22))
            fun next(of: WorkStage) = NextWorks.next(index, StageDue.of(index, of, listOf("site")), 2).map { it.key }
            val statistics = WorkStage.WORK_MANNER_MAKING
            val ready = mutableListOf<List<ItemKey>>()
            val listener = ApplicationEventPublisher { event ->
                assertEquals(WorkFieldFillEvent, event)
                ready.add(next(statistics))
            }
            WorkFieldFills().commit(index, listener, completed = 0)
            assertTrue(ready.isEmpty())
            assertTrue(next(statistics).isEmpty())
            stage.done(index, keys.take(1), takenAt)
            WorkFieldFills().commit(index, listener, completed = 1)
            assertEquals(listOf(keys.take(1)), ready)
            assertEquals(keys.drop(1), next(stage))
            stage.done(index, keys.drop(1), takenAt)
            WorkFieldFills().commit(index, listener, completed = 1)
            assertEquals(keys, ready.last())
            assertTrue(next(stage).isEmpty())
        }
    }
}
