package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Matrix
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.vector.Vectors
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class PreparationTest {
    @Test
    fun `calibration reads direct answers in score order across gaps and portion boundaries`() {
        val rows = listOf(portion(5, 11), portion(71))
        val ids = longArrayOf(71, 71, 3, 11, 11, 11, 11, 5, 71, 400, 9, 5)
        val values = intArrayOf(2, 1, 1, 2, 1, 0, 3, 0, 2, 1, 1, 1)
        val held = HeldOutScores(ids, values, FloatArray(ids.size) { it.toFloat() })
        val made = answersOf(rows, held)
        assertEquals(listOf(0, 1, 3, 5, 6, 8, 11), made.map { it.score.toInt() })
        assertEquals(listOf("c", "b", "c", "a", "d", "c", "b"), made.map { it.value })
        assertEquals(listOf(true, false, true, false, false, true, false), made.map { it.yes })
        assertEquals(listOf(true, false, true, true, false, true, false), made.map { it.named })
        assertEquals(emptyList(), answersOf(emptyList(), held))
    }

    private fun portion(vararg ids: Long): FacetData {
        val keys = listOf("a", "b", "c", "d")
        val empty = List(ids.size) { intArrayOf() }
        val yes = List(ids.size) { intArrayOf(2) }
        val no = List(ids.size) { intArrayOf(1) }
        val task =
            SuggestionTask(
                itemIds = ids,
                inputs = emptyList(),
                values = Matrix(keys.size, 0),
                valueKeys = keys,
                assigned = List(ids.size) { intArrayOf(2, 1) },
                confirmed = yes,
                rejected = no,
                context = empty,
                contextKeys = emptyList(),
                examples = List(ids.size) { intArrayOf(2, 0) },
            )
        return FacetData(
            ids.toList(),
            keys,
            task,
            empty,
            BooleanArray(ids.size) { ids[it] == 11L },
            BooleanArray(ids.size),
            yes,
            no,
            keys.map { ValueKey.Word(it) },
            InputsTaken.of(null, null, emptyList(), emptyList()),
        )
    }

    @Test
    fun `group results keep the value and score of every position even across empty groups`() {
        val random = Random(42)
        val count = 57
        val groups =
            List(22) { group ->
                List(count) { row ->
                    val size = if (row == 0 || group == 1) 0 else random.nextInt(40)
                    OpenChoice.Opened(IntArray(size) { random.nextInt(20000) }, FloatArray(size) { random.nextFloat() })
                }
            }
        val united = OpenChoice.together(groups, count)
        assertEquals(count, united.size)
        united.forEachIndexed { r, row ->
            assertContentEquals(groups.flatMap { it[r].values.asList() }.toIntArray(), row.values)
            assertContentEquals(groups.flatMap { it[r].scores.asList() }.toFloatArray(), row.scores)
        }
        assertEquals(0, OpenChoice.together(emptyList(), 1).single().values.size)
    }

    @Test
    fun `fingerprint bytes match the previous format across portions and missing or empty fields`() {
        val keys = listOf("tags", "languages", "genre", "tags", "age-rating")
        val items: List<Map<String, List<ValueKey>>> =
            listOf(
                mapOf(
                    "tags" to listOf(ValueKey.Tag(9), ValueKey.Tag(12)),
                    "languages" to listOf(ValueKey.Word("ru"), ValueKey.Word("en")),
                    "genre" to listOf(ValueKey.Word("ёж;+=,𐐀")),
                    "absent" to listOf(ValueKey.Word("ignored")),
                    "age-rating" to emptyList(),
                ),
                emptyMap(),
                mapOf("languages" to emptyList(), "tags" to listOf(ValueKey.Tag(5))),
                mapOf("genre" to listOf(ValueKey.Word("x"), ValueKey.Word("x"))),
            )
        for (facet in listOf("languages", "tags", "age-rating", "genre", "absent")) {
            val bases = WorkBases(facet, keys)
            val expected = ArrayList<String>()
            val others = ArrayList<String>()
            val rows = items.mapIndexed { i, item ->
                val fields =
                    item
                        .filterKeys { it in keys }
                        .toSortedMap()
                        .map { (f, v) ->
                            f to f + "=" + v.map { it.text }.sorted().joinToString("+")
                        }
                expected += "$i:bge-m3@$i:" + fields.firstOrNull { it.first == facet }?.second.orEmpty()
                others += "$i:" + fields.filter { it.first != facet }.joinToString(";") { it.second }
                bases.row(i.toLong(), "bge-m3", i.toLong(), item).also {
                    assertContentEquals(expected.last().toByteArray(), it.own)
                    assertContentEquals(others.last().toByteArray(), it.others)
                }
            }
            val print = WorksPrint()
            print.add(rows.take(1).toTypedArray())
            print.add(emptyArray())
            print.add(rows.drop(1).toTypedArray())
            assertEquals(Vectors.keyOf(expected.joinToString(",")), print.works())
            assertEquals(Vectors.keyOf(others.joinToString(",")), print.others())
        }
    }
}
