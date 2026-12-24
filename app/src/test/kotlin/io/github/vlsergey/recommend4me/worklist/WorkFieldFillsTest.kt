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
    fun `only changes to chapters and effective language make word statistics due, even during field filling`() {
        temporaryIndex { index ->
            val statistics = WorkStage.WORK_MANNER_MAKING
            val sources = listOf("site")
            index.replace(
                keys.map { ListRow(it, it, 0, false, first, first, values(), emptyMap(), emptyMap(), "title") }
            )
            stage.done(index, keys, first)
            statistics.done(index, keys.take(1), first)
            index.stages.changed(StageDue.requiredKey(stage, "site"), Instant.ofEpochSecond(22))
            fun next(of: WorkStage) = NextWorks.next(index, StageDue.of(index, of, sources), 2).map { it.key }
            val events = mutableListOf<Any>()
            WorkFieldFills().commit(index, { events.add(it) }, completed = 0)
            assertTrue(events.isEmpty())
            val unrelated = WorkDatum.entries - statistics.reads.toSet()
            unrelated.forEach { input -> index.set(input.column, keys.associateWith { takenAt }) }
            assertTrue(next(statistics).isEmpty())
            index.set(WorkDatum.ITEM_CHAPTER_TEXTS.column, mapOf(keys.first() to takenAt))
            assertEquals(keys, next(stage))
            assertEquals(keys.take(1), next(statistics))
            statistics.done(index, keys.take(1), takenAt)
            index.set(WorkDatum.WORK_LANGUAGE.column, mapOf(keys.last() to takenAt))
            assertEquals(keys.drop(1), next(statistics))
            val pending = NextWorks.next(index, StageDue.of(index, statistics, sources), 2).single()
            assertEquals(setOf(WorkDatum.WORK_LANGUAGE), pending.changed)
            assertEquals(keys, next(stage))
        }
    }

    @Test
    fun `only the leading language of the correct site filter is the marker`() {
        temporaryIndex { index ->
            val a = keys.first()
            val b = ItemKey("other", 1)
            val facets = mapOf("a" to listOf("ru", "en"), "b" to listOf("uk"), "tags" to listOf("x"))
            val items = listOf(a, b, keys.last())
            index.replace(items.map { ListRow(it, it, 0, false, first, first, values(), facets, emptyMap(), "title") })
            index.commit()
            val filters = mapOf(a.source to "a", b.source to "b")
            assertEquals(mapOf(a to "ru", b to "uk"), ListFacetValues.firstOf(index, listOf(a, b), filters))
            assertTrue(ListFacetValues.firstOf(index, items, mapOf(a.source to "missing")).isEmpty())
        }
    }

    @Test
    fun `the date follows the displayed language, including a correction or removal`() {
        temporaryIndex { index ->
            val key = keys.first()
            fun row(facets: Map<String, List<String>>) =
                ListRow(key, key, 0, false, first, first, values(), facets, emptyMap(), "title")
            val ru = mapOf("language" to listOf("ru"))
            val date = WorkDatum.WORK_LANGUAGE
            index.replace(listOf(row(ru).dated(date, first)))
            index.commit()
            val kept = index.written { ListKeptRows.of(it, key.source, listOf(key.id)).getValue(key.id) }
            var changes = 0
            fun dated(row: ListRow) = row.over(kept).datingLanguage(kept, "language", takenAt) { changes++ }
            assertEquals(first, dated(row(ru + ("tags" to listOf("new")))).dates[date])
            assertEquals(0, changes)
            assertEquals(takenAt, dated(row(mapOf("language" to listOf("en")))).dates[date])
            assertEquals(takenAt, dated(row(emptyMap())).dates[date])
            assertEquals(2, changes)
        }
    }
}
