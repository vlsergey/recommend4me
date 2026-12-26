package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemOrder
import io.github.vlsergey.recommend4me.model.Predicted
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ListKeptRowsTest {
    private fun row(
        id: Long,
        facets: Map<String, List<String>> = mapOf("tags" to listOf("t1", "t2"), "kind" to emptyList()),
        numbers: Map<String, Double> = mapOf("words" to 900.0, "chars" to 5400.5),
        title: String = "The title of $id",
        linked: Boolean = true,
        graded: Boolean = false,
    ) =
        ListRow(
            key = ItemKey("site", id),
            work = ItemKey("site", 1L),
            rank = if (id == 1L) 0 else 1,
            linked = linked,
            updatedAt = Instant.ofEpochMilli(1_700_000_000_123),
            firstSeenAt = Instant.ofEpochMilli(1_600_000_000_456),
            values = RowValues(if (graded) Instant.EPOCH else null, 7.2345, 0.4567, 3.3),
            facets = facets,
            numbers = numbers,
            title = title,
        )

    @Test
    fun `the formula caps each factor before paging and breaks ties by the original grade then interest`() {
        temporaryIndex { index ->
            val predictions =
                listOf(
                    Predicted(5.0, 1.0),
                    Predicted(8.0, 0.8),
                    Predicted(10.0, 0.5),
                    Predicted(21.0, 0.5),
                    Predicted(4.0, 1.5),
                    Predicted(0.0, 0.1),
                    Predicted(0.0, 0.9),
                    Predicted(11.0, null),
                    null,
                )
            val items = predictions.indices.map { row(it + 1L) }
            val values = predictions.map { RowValues.of(null, it, null, null, answered = false) }
            assertEquals(listOf(5.0, 6.4, 5.0, 5.0, 4.0, 0.0, 0.0, 10.0, null), values.map { it.expected })
            val byKey = items.map { it.key }.zip(values).toMap()
            index.replace(items)
            index.setValues(byKey)
            index.commit()
            fun page(order: ItemOrder, offset: Int = 0, limit: Int = items.size) =
                ListMarking.page(index, emptyMap(), "", byKey.keys, true, order, offset, limit).second.map { it.id }
            assertEquals(listOf(8L, 2L, 4L), page(ItemOrder.SCORE, limit = 3))
            assertEquals(listOf(3L, 1L, 5L, 7L, 6L, 9L), page(ItemOrder.SCORE, offset = 3))
            assertEquals(listOf(4L, 8L, 3L, 2L, 1L, 5L, 7L, 6L, 9L), page(ItemOrder.GRADE))
            assertEquals(listOf(5L, 1L, 7L, 2L, 4L, 3L, 6L, 8L, 9L), page(ItemOrder.INTEREST))
        }
    }

    @Test
    fun `a document read as written is its row's, and is no longer of a row changed in anything it holds`() {
        temporaryIndex { index ->
            val a = row(1L)
            val b = row(2L, linked = false, numbers = emptyMap(), facets = mapOf("tags" to listOf("t3")))
            index.replace(listOf(a, b))
            index.commit()
            val kept = index.written { ListKeptRows.of(it, "site", listOf(1L, 2L, 99L)) }
            assertEquals(setOf(1L, 2L), kept.keys)
            assertTrue(a.sameAs(kept.getValue(1L)))
            assertTrue(b.sameAs(kept.getValue(2L)))
            val written = kept.getValue(1L)
            assertFalse(row(1L, facets = mapOf("tags" to listOf("t1"))).sameAs(written), "a value fewer")
            assertFalse(row(1L, facets = mapOf("tags" to listOf("t1", "t2"), "kind" to listOf("k"))).sameAs(written))
            assertFalse(row(1L, numbers = mapOf("words" to 901.0, "chars" to 5400.5)).sameAs(written), "a number")
            assertFalse(row(1L, title = "Another").sameAs(written), "the title")
            assertFalse(row(1L, linked = false).sameAs(written), "of a work of one item")
            assertFalse(row(1L, graded = true).sameAs(written), "graded")
        }
    }

    @Test
    fun `model fields can replace acknowledged legacy dates but leave pending relists to the list writer`() {
        temporaryIndex { index ->
            val old = Instant.parse("2026-12-06T16:43:42.326Z")
            val precise = Instant.parse("2026-12-06T16:43:42.326862Z")
            val at = Instant.parse("2026-12-14T20:20:21.474Z")
            val before =
                row(1L)
                    .dated(WorkDatum.ITEM_OTHER_FIELDS, old)
                    .dated(WorkDatum.TEXT_FIELD_VECTORS, old)
                    .dated(WorkDatum.TEXT_MANNERS, old)
            index.replace(listOf(before))
            WorkStage.WORK_PREDICTING.done(index, listOf(before.key), old)
            index.commit()
            fun written() = index.written { ListKeptRows.of(it, "site", listOf(1L)) }.getValue(1L)
            val kept = written()
            val fresh = row(1L).dated(WorkDatum.ITEM_OTHER_FIELDS, precise).dated(WorkDatum.ITEM_TEXT_FIELDS, precise)
            assertTrue(fresh.datedOtherThan(kept))
            assertNull(fresh.withModelFields(kept, setOf(1L), at))
            assertNotNull(before.withModelFields(kept, setOf(1L), at))
            assertNull(fresh.withModelFields(null, emptySet(), at))
            index.replace(listOf(assertNotNull(fresh.withModelFields(kept, setOf(2L), at))))
            index.commit()
            val after = written()
            assertFalse(fresh.datedOtherThan(after))
            assertEquals(at, after.dates[WorkDatum.MODEL_FIELD_VALUES])
            assertEquals(old, after.dates[WorkDatum.TEXT_MANNERS])
            assertEquals(old, after.stages[WorkStage.WORK_PREDICTING])
        }
    }

    @Test
    fun `a mark never publishes a batch in progress or replaces its prediction`() {
        temporaryIndex { index ->
            val first = row(1L)
            index.replace(listOf(first))
            index.commit()
            val graded = row(1L, graded = true)
            index.replace(listOf(row(2L)))
            index.updateMarks { mapOf(first.key to RowValues(Instant.EPOCH, null, 1.0, null)) }
            fun visible() = index.searching { ListKeptRows.of(it, "site", listOf(1L, 2L)) }
            val before = visible()
            assertEquals(setOf(1L), before.keys)
            assertTrue(first.sameAs(before.getValue(1L)))
            index.commit()
            val after = visible()
            assertEquals(setOf(1L, 2L), after.keys)
            assertTrue(graded.sameAs(after.getValue(1L)))
            val visiblePrediction = ListGlances.of(index, listOf(first.key)).getValue(first.key).prediction
            assertEquals(ListDocuments.kept(first.values.prediction), visiblePrediction)
        }
    }

    @Test
    fun `the order of a facet's values is no change — neither another row nor a dictionary's draft`() {
        temporaryIndex { index ->
            index.replace(listOf(row(1L, facets = mapOf("tags" to listOf("t1", "t2", "t3")))))
            index.commit()
            val written = index.written { ListKeptRows.of(it, "site", listOf(1L)) }.getValue(1L)
            // The drafts of a work read by its key and of every work come in orders of their own
            val reordered = row(1L, facets = mapOf("tags" to listOf("t3", "t1", "t2")))
            assertTrue(reordered.sameAs(written), "the same values in another order")
            assertFalse(reordered.draftedOtherThan(written, setOf("tags")), "no draft of a dictionary changed")
            assertTrue(row(1L, facets = mapOf("tags" to listOf("t1", "t4"))).draftedOtherThan(written, setOf("tags")))
        }
    }
}
