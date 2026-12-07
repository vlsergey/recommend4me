package io.github.vlsergey.recommend4me.scenario.size

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The words to a character a type learns of the one example it has — a work whose site states its words and whose text
 * is kept —: the size a site does not state worked out by its ratio, kept with the pair as the duplicates are searched;
 * a text counted as it is written. Of a content type and two sites of their own ([TYPE], [SITE_A], [SITE_B]): the model
 * learns of no other class's chapters.
 */
class WordsPerCharSteps(
    private val stores: Stores,
    private val contexts: SourceContexts,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The work's one chapter kept as its site gives it: the [word] [times] over, each followed by a space. */
    @Given("the site {string} gives the text of the work {string}: the word {string} {int} time(s)")
    fun text(source: String, work: String, word: String, times: Int) {
        val text = if (times == 1) word else "$word ".repeat(times)
        contexts.of(source).items.saveParts(idOf(source, work), listOf(PartData("1", 0, null, text)))
    }

    @Then("the text of the work {string} of {string} is counted {int} word(s) of {int} characters")
    fun counted(work: String, source: String, words: Int, chars: Int) {
        val id = idOf(source, work)
        val counted = stores.source(source)!!.parts.counts.counted(listOf(id)).getValue(id)
        assertEquals(words.toDouble() to chars.toDouble(), counted)
    }

    /**
     * The words the search of the duplicates compared the pair of works ("<work> of <site>") by, kept with it: what the
     * pairs are sorted by.
     */
    @Then(
        "the search of the duplicates of {string} kept the pair of works {string} and {string} as of {int} words and " +
            "of {int} to {int} words"
    )
    fun kept(type: String, a: String, b: String, words: Int, from: Int, to: Int) {
        val (one, two) = keyOf(a) to keyOf(b)
        val store = stores.type(type)!!
        val pair = store.links.ordered(one, two)
        val row = store.duplicates.reads.ofPairs(listOf(pair)).single()
        val (first, second) = if (pair.first == one) row.words to row.otherWords else row.otherWords to row.words
        assertEquals(words.toFloat(), first)
        assertTrue(second!! in from.toFloat()..to.toFloat(), "$second")
    }

    private fun keyOf(named: String) =
        named.substringAfterLast(" of ").let { ItemKey(it, idOf(it, named.substringBeforeLast(" of "))) }

    companion object {
        /** The content type of the scenario and its sites: one states the words of a work, the other its characters. */
        const val TYPE = "sizes"
        const val SITE_A = "sizesa"
        const val SITE_B = "sizesb"
    }
}
