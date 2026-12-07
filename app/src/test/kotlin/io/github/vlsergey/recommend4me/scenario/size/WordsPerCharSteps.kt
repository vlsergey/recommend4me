package io.github.vlsergey.recommend4me.scenario.size

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.DuplicateSort
import io.github.vlsergey.recommend4me.api.model.DuplicateVerdict
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The words to a character a type learns of the one example it has — a work whose site states its words and whose text
 * is kept —: the size a site does not state worked out by its ratio, kept with the pair as the duplicates are searched
 * and the pairs ordered by it. Of a content type and two sites of their own ([TYPE], [SITE_A], [SITE_B]): the model
 * learns of no other class's chapters.
 */
class WordsPerCharSteps(
    private val stores: Stores,
    private val siteWorks: SiteWorkSteps,
    private val duplicates: DuplicatesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The work's one chapter as its site's page of it gives it: the [word] [times] over, each followed by a space. */
    @Given("the site {string} gives the text of the work {string}: the word {string} {int} time(s)")
    fun text(source: String, work: String, word: String, times: Int) {
        val text = if (times == 1) word else "$word ".repeat(times)
        siteWorks.sendChapters(source, work, listOf(PartData("1", 0, null, text)))
    }

    /**
     * The pairs said [word] the screen of the duplicates shows ordered by their size: the pair of works ("<work> of
     * <site>") ordered by the mean of the words of the two, of [from] to [to] — the words its site states of the one,
     * worked out of its characters of the other —, what its chance is multiplied by.
     */
    @Then(
        "the duplicates of {string} said {word}, ordered by their size, show the pair of works {string} and {string} " +
            "as of {int} to {int} words"
    )
    fun bySize(type: String, word: String, a: String, b: String, from: Int, to: Int) {
        val own = setOf(keyOf(a), keyOf(b))
        val verdicts = listOf(DuplicateVerdict.valueOf(word))
        val page = duplicates.getDuplicates(type, false, 0, PAGE, DuplicateSort.SIZE, verdicts, false, false).body!!
        val pair =
            assertNotNull(
                page.pairs.firstOrNull {
                    setOf(ItemKey(it.first.source, it.first.item), ItemKey(it.second.source, it.second.item)) == own
                },
                "the pair of $a and $b among ${page.pairs.size}",
            )
        val chance = assertNotNull(pair.chance, "the chance of the pair").toDouble()
        val size = assertNotNull(pair.priority, "what the pair is ordered by").toDouble() / chance
        assertTrue(size in from.toDouble()..to.toDouble(), "the pair of $a and $b as of $size words")
    }

    private fun keyOf(named: String) =
        named.substringAfterLast(" of ").let { ItemKey(it, idOf(it, named.substringBeforeLast(" of "))) }

    companion object {
        /** The content type of the scenario and its sites: one states the words of a work, the other its characters. */
        const val TYPE = "sizes"
        const val SITE_A = "sizesa"
        const val SITE_B = "sizesb"

        /** The pairs of a page: the largest the server gives. */
        private const val PAGE = 200
    }
}
