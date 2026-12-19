package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.tag.TagHierarchy
import io.github.vlsergey.recommend4me.value.ValueKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class AnswersTest {
    private fun answer(facet: String, word: String, added: Boolean = true) =
        FacetCorrection(1L, facet, ValueKey.Word(word), added, null)

    @Test
    fun `a portion takes just its items and the complete fields even without an answer`() {
        val first = listOf(answer("languages", "ru", false), answer("languages", "en"))
        val other = listOf(answer("tags", "other").copy(itemId = 2L))
        val snapshot = Answers(mapOf(1L to first, 2L to other), mapOf(2L to setOf("tags"), 3L to setOf("languages")))
        val site = mapOf(3L to mapOf("languages" to listOf("ru")))
        val part = snapshot.portion(listOf(3L, 1L, 4L), site)
        assertSame(site, part.site)
        assertSame(first, part.corrections[1L])
        assertEquals(first, part.corrections.values.flatten())
        assertEquals(mapOf(3L to setOf("languages")), part.complete)
        assertEquals(other + first, snapshot.portion(listOf(2L, 1L), emptyMap()).corrections.values.flatten())
    }

    @Test
    fun `replaced and new facets follow the untouched ones in answer order without changing the site`() {
        val ru = ValueKey.Word("ru")
        val en = ValueKey.Word("en")
        val other = listOf(ValueKey.Word("kept"))
        val site =
            linkedMapOf("languages" to listOf(ru), "other" to other, "removed" to listOf(ru), "empty" to emptyList())
        val edits =
            listOf(
                answer("new", "ru"),
                answer("languages", "ru", false),
                answer("new", "ru"),
                answer("languages", "en"),
                answer("removed", "ru", false),
                answer("other", "kept"),
                answer("new", "en"),
                answer("missing", "ru", false),
            )
        val result = Corrected.facets(site, edits, setOf("languages"))
        assertEquals(listOf("other", "new", "languages"), result.keys.toList())
        assertSame(other, result["other"])
        assertEquals(listOf(ru, en), result.getValue("new"))
        assertEquals(listOf(en), result.getValue("languages"))
        assertEquals(listOf(ru), site.getValue("languages"))
        assertEquals(listOf(ru), site.getValue("removed"))
    }

    @Test
    fun `the hierarchy owns only its corrected lists even when no tag was answered on`() {
        val tags = listOf(ValueKey.Tag(1L))
        val other = listOf(ValueKey.Word("x"))
        val site = mapOf("tags" to tags, "other" to other)
        val links = mapOf("tags" to TagHierarchy(mapOf(1L to setOf(2L))))
        for (edits in listOf(emptyList(), listOf(answer("languages", "ru")))) {
            val out = TagHierarchy.corrected(site, edits, links)
            assertSame(other, out["other"])
            assertEquals(listOf(ValueKey.Tag(1L), ValueKey.Tag(2L)), out.getValue("tags"))
            assertSame(tags, site["tags"])
        }
    }
}
