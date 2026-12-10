package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.value.ValueKey
import kotlin.test.Test
import kotlin.test.assertEquals

class TagHierarchyTest {

    // The slow burn → the romance → the relations; the fluff → the romance
    private val h =
        TagHierarchy(mapOf(SLOW_BURN to setOf(ROMANCE), ROMANCE to setOf(RELATIONS), FLUFF to setOf(ROMANCE)))

    private fun answer(tag: Long, added: Boolean) = FacetCorrection(1, "tags", ValueKey.Tag(tag), added, null)

    private fun keys(vararg tags: Long) = tags.map(ValueKey::Tag)

    @Test
    fun `a tag gives the work every tag above it`() {
        assertEquals(keys(SLOW_BURN, ROMANCE, RELATIONS), h.close(keys(SLOW_BURN), emptySet()))
        assertEquals(setOf(ROMANCE, RELATIONS), h.ancestors(FLUFF))
        assertEquals(setOf(ROMANCE, SLOW_BURN, FLUFF), h.descendants(RELATIONS))
    }

    @Test
    fun `a tag the user said the work has not takes every tag under it, over any has`() {
        val corrected =
            TagHierarchy.corrected(
                mapOf("tags" to keys(SLOW_BURN, DRAMA)),
                listOf(answer(FLUFF, true), answer(ROMANCE, false)),
                mapOf("tags" to h),
            )
        // Not the slow burn nor the fluff, under the romance taken away; not the romance; the relations still not said
        // of
        assertEquals(keys(DRAMA), corrected["tags"])
    }

    @Test
    fun `a tag above another is put before it, the order of the rest kept`() {
        // By chance: the slow burn, the drama, the relations, the romance
        val ordered = h.parentsFirst(listOf(SLOW_BURN, DRAMA, RELATIONS, ROMANCE)) { it }
        // The romance and the relations above the slow burn, before it — the relations first, above the romance
        assertEquals(listOf(RELATIONS, ROMANCE, SLOW_BURN, DRAMA), ordered)
        // Tags unrelated keep their order
        assertEquals(listOf(DRAMA, FLUFF), h.parentsFirst(listOf(DRAMA, FLUFF)) { it })
    }

    @Test
    fun `a has of a tag is a has of every tag above it, for the model to learn`() {
        val expanded = h.expand("tags", listOf(answer(SLOW_BURN, true), answer(DRAMA, false)))
        assertEquals(keys(SLOW_BURN, ROMANCE, RELATIONS).toSet(), expanded.filter { it.added }.map { it.key }.toSet())
        assertEquals(keys(DRAMA).toSet(), expanded.filter { !it.added }.map { it.key }.toSet())
        val rejected = h.expand("tags", listOf(answer(ROMANCE, false)))
        assertEquals(keys(ROMANCE, SLOW_BURN, FLUFF).toSet(), rejected.filter { !it.added }.map { it.key }.toSet())
    }

    private companion object {
        const val SLOW_BURN = 1L
        const val ROMANCE = 2L
        const val RELATIONS = 3L
        const val FLUFF = 4L
        const val DRAMA = 5L
    }
}
