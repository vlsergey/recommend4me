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
    private val last = Instant.ofEpochSecond(22)
    private val takenAt = Instant.ofEpochSecond(33, 123456789)
    private val batch = FieldBatch(first, last, Instant.ofEpochSecond(33, 123456000))
    private val keys = listOf(ItemKey("site", 1), ItemKey("site", 2))

    private fun portion(more: Boolean, start: Instant? = first) =
        TakenPortion(
            listOf(TakenWork(keys.first(), emptySet(), start), TakenWork(keys.last(), emptySet(), last)),
            takenAt,
            more,
        )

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
                assertEquals(listOf(batch.asOf, batch.asOf), dates)
                events.add(event)
            }
            fills.commit(index, listener, portion(false), 0)
            val published = events.filterIsInstance<WorkFieldFillEvent>().single().batch
            assertEquals(first, published.first)
            assertEquals(last, published.last)
            assertEquals(batch.asOf, published.asOf)
            assertEquals(
                listOf(
                    AnsweredWorkFieldFillEvent(batch),
                    InterestMarkedWorkFieldFillEvent(batch),
                    RatedWorkFieldFillEvent(batch),
                    WorkFieldFillEvent(batch, true),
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
                fills.commit(index, { events.add(it) }, portion(true), 0)
                return events
            }
            val general = WorkFieldFillEvent(batch, false)
            assertEquals(listOf<Any>(general), emitted(values()))
            assertEquals(listOf(AnsweredWorkFieldFillEvent(batch), general), emitted(values(answered = true)))
            assertEquals(listOf(RatedWorkFieldFillEvent(batch), general), emitted(values(grade = true)))
            Interest.LEVELS.forEach { level ->
                assertEquals(listOf(InterestMarkedWorkFieldFillEvent(batch), general), emitted(values(level = level)))
            }
        }
    }

    @Test
    fun `a deferred work prevents completion and a fully deferred portion tells nothing`() {
        temporaryIndex { index ->
            val events = mutableListOf<Any>()
            val listener = ApplicationEventPublisher { events.add(it) }
            val taken = portion(false, null)
            WorkFieldFills().commit(index, listener, taken, 2)
            assertTrue(events.isEmpty())
            WorkFieldFills().commit(index, listener, taken, 1)
            assertEquals(WorkFieldFillEvent(FieldBatch(null, last, batch.asOf), false), events.single())
            WorkFieldFills().commit(index, listener, taken, 0)
            assertEquals(WorkFieldFillEvent(FieldBatch(null, last, batch.asOf), true), events.last())
        }
    }
}
