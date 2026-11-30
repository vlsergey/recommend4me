package io.github.vlsergey.recommend4me.likeness

import io.github.vlsergey.recommend4me.item.ItemKey
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The likeness of works to a marked thing, measured among the catalogue: a work of a thing alike the mark is a surprise
 * among many, its strength high and the match shown; a work of a thing like any other is no surprise; a match the user
 * said is not alike never counts.
 */
class MarkLikenessTest {
    private val random = Random(7)

    private fun unit(v: FloatArray): FloatArray {
        val n = sqrt(v.sumOf { it.toDouble() * it }).toFloat()
        return FloatArray(v.size) { v[it] / n }
    }

    private fun randomVector() = unit(FloatArray(DIM) { random.nextFloat() - 0.5f })

    private val markVector = randomVector()
    private val catalogue = (1..CATALOGUE).associate { ItemKey("s", it.toLong()) to randomVector() }
    private val owner = ItemKey("s", 0)

    /** The [mark] measured among the catalogue, the marked work's own thing in it too. */
    private fun likeness(mark: Marked): MarkLikeness {
        val all = catalogue + (owner to markVector)
        val center = FloatArray(DIM) { k -> all.values.sumOf { it[k].toDouble() }.toFloat() / all.size }
        return MarkLikeness.of(listOf(mark), center) { action ->
            all.forEach { (key, v) -> action(key, listOf("t" to v)) }
        }
    }

    @Test
    fun `a work of a thing alike the mark is a surprise among the catalogue, one like any other none`() {
        val likeness = likeness(Marked(owner, "t", 1, markVector))
        val alike = unit(FloatArray(DIM) { markVector[it] + 0.05f * (random.nextFloat() - 0.5f) })
        val row = likeness.rowOf(ItemKey("s", -1), listOf("r" to alike))!!
        assertTrue(row.strength[0] >= MarkLikeness.SHOWN_FROM, "strength ${row.strength.toList()}")
        val match = likeness.matches(ItemKey("s", -1), row, 3).single()
        assertEquals("r", match.ref)
        assertEquals(owner, match.mark.owner)

        val other = likeness.rowOf(ItemKey("s", -2), listOf("r" to randomVector()))!!
        assertTrue(other.strength[0] < MarkLikeness.SHOWN_FROM, "strength ${other.strength.toList()}")
        assertTrue(likeness.matches(ItemKey("s", -2), other, 3).isEmpty())
        // The marked work's own mark is never a match of its own
        assertTrue(likeness.matches(owner, row, 3).isEmpty())
    }

    @Test
    fun `a match said not alike never counts`() {
        val alikeKey = ItemKey("s", -1)
        val alike = unit(FloatArray(DIM) { markVector[it] + 0.05f * (random.nextFloat() - 0.5f) })
        val rejected = Marked(owner, "t", 1, markVector, awayFrom = listOf(alike), rejected = setOf(alikeKey to "r"))
        val row = likeness(rejected).rowOf(alikeKey, listOf("r" to alike))!!
        assertTrue(row.strength[0] < MarkLikeness.SHOWN_FROM, "strength ${row.strength.toList()}")
    }

    private companion object {
        const val DIM = 64
        const val CATALOGUE = 60
    }
}
