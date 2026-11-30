package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.model.ModelsController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

/**
 * EVERY METHOD OF A FACET MEASURED SIDE BY SIDE, on the user's press on the page of the models: the comparison is begun
 * at once and answered as it is, every method waiting; the queue measures each on the works the user answered the facet
 * on, and the comparison ends with every method's quality or its failure; a facet the source has not is refused.
 */
class FacetComparisonTest : TwoSitesTestBase() {
    @Autowired lateinit var models: ModelsController

    @Test
    fun `a facet's methods are compared in the queue, every one measured or failed, the comparison ended`() {
        (1..COUNT).forEach { k ->
            val sea = k % 2 == 0
            alpha("fc$k|Tide $k|${if (sea) "sea,ships" else "land,farms"}|${if (sea) "Ships at sea" else "Farms"} $k||")
        }
        background.run()
        val facet = Books.TAGS.key
        // The works of the facet: those the user answered on
        (1..COUNT).forEach { k ->
            val tag = tagOf("alpha", if (k % 2 == 0) "sea" else "land")
            corrections.correctFacet("alpha", idOf("alpha", "fc$k"), FacetCorrection(facet, added = true, key = tag))
        }

        val begun = models.startFacetComparison("books", "alpha", facet).body!!
        assertNull(begun.finishedAt)
        assertTrue(begun.methods.isNotEmpty())
        assertTrue(begun.methods.all { it.state == MethodQuality.State.WAITING }, "${begun.methods.map { it.state }}")

        background.run()
        val ended = models.getFacetComparison("books", "alpha", facet).body!!
        assertNotNull(ended.finishedAt)
        assertEquals(begun.methods.map { it.method }, ended.methods.map { it.method })
        ended.methods.forEach { m ->
            assertTrue(m.state == MethodQuality.State.DONE || m.state == MethodQuality.State.FAILED, "${m.method}")
            if (m.state == MethodQuality.State.FAILED) assertNotNull(m.error, m.method)
        }
        // The methods of this build, each with its quality of the facet; the counting one of the tests tells none
        listOf("bilinear-2", "naive-bayes-1").forEach { method ->
            val m = ended.methods.single { it.method == method }
            assertEquals(MethodQuality.State.DONE, m.state, method)
            assertNotNull(m.quality, method)
            assertTrue(m.millis != null, method)
        }
        assertEquals(COUNT, ended.items)

        assertEquals(404, models.startFacetComparison("books", "alpha", "no-such-facet").statusCode.value())
        assertEquals(404, models.startFacetComparison("books", "nowhere", facet).statusCode.value())
        assertEquals(404, models.getFacetComparison("books", "beta", "no-such-facet").statusCode.value())
        (1..COUNT).forEach { k ->
            val tag = tagOf("alpha", if (k % 2 == 0) "sea" else "land")
            corrections.uncorrectFacet("alpha", idOf("alpha", "fc$k"), facet, tag)
        }
    }

    private companion object {
        const val COUNT = 16
    }
}
