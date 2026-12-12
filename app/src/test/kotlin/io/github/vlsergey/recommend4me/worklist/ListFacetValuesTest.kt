package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class ListFacetValuesTest {
    private fun row(id: Long, facets: Map<String, List<String>>, words: Double? = null, source: String = "site") =
        ListRow(
            key = ItemKey(source, id),
            work = ItemKey(source, id),
            rank = 0,
            linked = false,
            updatedAt = Instant.EPOCH,
            firstSeenAt = Instant.EPOCH,
            values = RowValues(false, null, null, null),
            facets = facets,
            numbers = listOfNotNull(words?.let { "words" to it }).toMap(),
            title = "$id",
        )

    /** Every item's values of the index, as written last — a value of none, an item of none, one written again. */
    private fun every(index: ListIndex): Map<Long, Set<String>> =
        ListFacetValues.everyItem(index, "site", listOf("tags", "kind"), listOf("words")).let { rows ->
            rows.ids.indices.associate { i -> rows.ids[i] to rows.values[i].map { rows.names[it] }.toSet() }
        }

    @Test
    fun `every item's values read of the doc values, by number, as written last`() {
        temporaryIndex { index ->
            index.replace(
                listOf(
                    row(1L, mapOf("tags" to listOf("t1", "t2"), "kind" to listOf("k"))),
                    row(2L, mapOf("tags" to emptyList(), "kind" to listOf("k")), words = 900.0),
                    row(3L, mapOf("tags" to listOf("t2"))),
                )
            )
            index.commit()
            assertEquals(
                mapOf(
                    1L to setOf("tags:t1", "tags:t2", "kind:k"),
                    2L to setOf("kind:k"),
                    3L to setOf("tags:t2"),
                ),
                every(index),
            )
            // The numbers by the items' places, nought of one not known
            val sized = ListFacetValues.everyItem(index, "site", emptyList(), listOf("words"))
            assertEquals(listOf(1L, 2L, 3L), sized.ids.asList())
            assertEquals(listOf(0.0, 900.0, 0.0), sized.numbers.getValue("words").asList())
            // An item written again with a value more, in a segment of its own
            index.replace(listOf(row(2L, mapOf("tags" to listOf("t3"), "kind" to listOf("k")))))
            index.commit()
            assertEquals(setOf("tags:t3", "kind:k"), every(index)[2L])
        }
    }

    /**
     * Every item of several sources read in one pass, each source's as it would be read alone: its own items, the ids
     * ascending as numbers ("site/10" after "site/9"), their values and numbers by their places.
     */
    @Test
    fun `the items of several sources read at once, each source's as of it alone`() {
        temporaryIndex { index ->
            index.replace(
                listOf(
                    row(10L, mapOf("tags" to listOf("t1")), words = 100.0),
                    row(9L, mapOf("tags" to listOf("t2")), words = 90.0),
                    row(7L, mapOf("kind" to listOf("k")), words = 70.0, source = "other"),
                )
            )
            index.commit()
            val read =
                ListFacetValues.everyItemOf(
                    index,
                    listOf("site", "other", "none"),
                    listOf("tags", "kind"),
                    listOf("words"),
                )
            read.forEach { (source, rows) ->
                val alone = ListFacetValues.everyItem(index, source, listOf("tags", "kind"), listOf("words"))
                assertEquals(alone.ids.asList(), rows.ids.asList(), source)
                assertEquals(alone.numbers.getValue("words").asList(), rows.numbers.getValue("words").asList(), source)
                assertEquals(
                    alone.values.map { v -> v.map { alone.names[it] }.toSet() },
                    rows.values.map { v -> v.map { rows.names[it] }.toSet() },
                    source,
                )
            }
            assertEquals(listOf(9L, 10L), read.getValue("site").ids.asList())
            assertEquals(listOf(90.0, 100.0), read.getValue("site").numbers.getValue("words").asList())
            assertEquals(
                listOf(setOf("kind:k")),
                read.getValue("other").values.map { v -> v.map { read.getValue("other").names[it] }.toSet() },
            )
            assertEquals(emptyList(), read.getValue("none").ids.asList())
        }
    }
}
