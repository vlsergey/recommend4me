package io.github.vlsergey.recommend4me.scenario.size

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.SizeNumber
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The words to a character a type learns of the one example it has — a work whose site states its words and whose text
 * is kept —: the size a site does not state worked out by its ratio, shown in the window of a pair and kept with the
 * pair as the duplicates are searched; a text counted as it is written. Of a content type and two sites of their own
 * ([TYPE], [SITE_A], [SITE_B]): the model learns of no other class's chapters.
 */
class WordsPerCharSteps(
    private val stores: Stores,
    private val contexts: SourceContexts,
    private val sizes: SizeSteps,
    private val duplicates: DuplicatesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** A work the site's page gives, stating its size ([SizeSteps.firstCaptured]). */
    @Given("the site {string} has the work {string} titled {string}, its page stating {string}")
    fun stated(source: String, work: String, title: String, stated: String) =
        sizes.firstCaptured(source, work, title, stated)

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

    /** The window of the pair: the words of the first as its site states them, its characters worked out. */
    @Then(
        "the window of the pair of {string} of {string} and {string} of {string} of {string} shows the first of " +
            "{int} words stated and {int} to {int} characters worked out"
    )
    fun first(a: String, aSource: String, b: String, bSource: String, type: String, words: Int, from: Int, to: Int) {
        val size = sizeOf(a, aSource, b, bSource, type).first
        assertEquals(SizeNumber(words.toDouble(), true), size.words)
        assertEquals(false, size.chars!!.stated)
        assertTrue(size.chars!!.value in from.toDouble()..to.toDouble(), "${size.chars}")
    }

    /** The window of the pair: the characters of the second as its site states them, its words worked out. */
    @Then(
        "the window of the pair of {string} of {string} and {string} of {string} of {string} shows the second of " +
            "{int} characters stated and {int} to {int} words worked out"
    )
    fun second(a: String, aSource: String, b: String, bSource: String, type: String, chars: Int, from: Int, to: Int) {
        val size = sizeOf(a, aSource, b, bSource, type).second
        assertEquals(SizeNumber(chars.toDouble(), true), size.chars)
        assertEquals(false, size.words!!.stated)
        assertTrue(size.words!!.value in from.toDouble()..to.toDouble(), "${size.words}")
    }

    /** The sizes of the pair's two works, as its window shows them, in the order asked. */
    private fun sizeOf(a: String, aSource: String, b: String, bSource: String, type: String) =
        duplicates.getDuplicatePair(type, aSource, idOf(aSource, a), bSource, idOf(bSource, b)).body!!.let { pair ->
            val row = pair.rows.single { it.key == SIZE }
            val ordered = if (pair.first.source == aSource) row.first to row.second else row.second to row.first
            ordered.first!! to ordered.second!!
        }

    /** The words the search of the duplicates compared the pair by, kept with it: what the pairs are sorted by. */
    @Then(
        "the pair of {string} of {string} and {string} of {string} of {string} is kept with {int} words of the first " +
            "and {int} to {int} of the second"
    )
    fun kept(a: String, aSource: String, b: String, bSource: String, type: String, words: Int, from: Int, to: Int) {
        val one = ItemKey(aSource, idOf(aSource, a))
        val two = ItemKey(bSource, idOf(bSource, b))
        val store = stores.type(type)!!
        val pair = store.links.ordered(one, two)
        val row = store.duplicates.reads.ofPairs(listOf(pair)).single()
        val (first, second) = if (pair.first == one) row.words to row.otherWords else row.otherWords to row.words
        assertEquals(words.toFloat(), first)
        assertTrue(second!! in from.toFloat()..to.toFloat(), "$second")
    }

    companion object {
        /** The content type of the scenario and its sites: one states the words of a work, the other its characters. */
        const val TYPE = "sizes"
        const val SITE_A = "sizesa"
        const val SITE_B = "sizesb"

        /** The row of the window of a pair of their sizes. */
        private const val SIZE = "size"
    }
}
