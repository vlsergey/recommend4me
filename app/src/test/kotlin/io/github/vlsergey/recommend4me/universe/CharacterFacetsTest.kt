package io.github.vlsergey.recommend4me.universe

import kotlin.test.Test
import kotlin.test.assertEquals

class CharacterFacetsTest {
    @Test
    fun `a secondary answer stays visible while the model still gives the character a main role`() {
        val main = UniverseFacets.CHARACTERS
        val secondary = UniverseFacets.SECONDARY_CHARACTERS
        val predictions = mapOf(main to listOf("11", "12"), secondary to listOf("12"))
        val answers = mapOf(secondary to listOf("12"))

        fun hidden(facet: String) =
            UniverseFacet.leftOut(facet, { predictions[it].orEmpty() }, { answers[it].orEmpty() })

        assertEquals(setOf("12"), hidden(main))
        assertEquals(setOf("11"), hidden(secondary))
    }

    @Test
    fun `main prevails for two explicit roles except for original characters`() {
        val both = listOf("11", UniverseFacet.ORIGINAL_FEMALE.toString(), UniverseFacet.ORIGINAL_MALE.toString())
        assertEquals(emptySet(), UniverseFacet.leftOut(UniverseFacets.CHARACTERS, { both }, { both }))
        assertEquals(setOf("11"), UniverseFacet.leftOut(UniverseFacets.SECONDARY_CHARACTERS, { both }, { both }))
    }
}
