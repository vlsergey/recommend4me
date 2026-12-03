package io.github.vlsergey.recommend4me.scenario.size

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.part.CharClasses
import io.github.vlsergey.recommend4me.scenario.author.AuthorSteps
import io.github.vlsergey.recommend4me.size.CharRule
import io.github.vlsergey.recommend4me.size.WordsPerChar
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The sizes of the works: what a site states of them, the model of the words to a character learnt of every source of
 * it, and the sizes the window of a pair shows, one stated, the other worked out.
 */
class SizeSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val authors: AuthorSteps,
    private val duplicates: DuplicatesController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * The site's page of the work first captured, as the extension sends it, stating what [stated] says of the work —
     * "<count> words", "<count> characters", "the fandom <name>", of commas apart: a page captured again of the same
     * head is the same item to the index of the list.
     */
    private fun firstCaptured(source: String, work: String, title: String, stated: String) {
        val said = stated.split(", ")
        val fandom = said.firstOrNull { it.startsWith(FANDOM) }?.removePrefix(FANDOM)
        val numbers =
            said
                .filter { !it.startsWith(FANDOM) }
                .joinToString(";") {
                    val (count, what) = it.split(' ')
                    val number =
                        when (what) {
                            "words" -> StandardNumbers.WORDS
                            "characters" -> StandardNumbers.CHARS
                            else -> error("No size in $what")
                        }
                    "${number.key}=$count"
                }
        val fandoms = fandom?.let { "${it.lowercase()}:$it" }.orEmpty()
        val page = "$work|$title||A tale of $title|||$fandoms|$numbers"
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", page))
    }

    /** A work the site's page gives by the author, stating its size, its fandom ([firstCaptured]). */
    @Given(
        "the site {string} has the work {string} titled {string} by the author {string} named {string}, its page " +
            "stating {string}"
    )
    fun stated(source: String, work: String, title: String, key: String, name: String, stated: String) {
        firstCaptured(source, work, title, stated)
        authors.work(source, work, title, key, name)
    }

    /** A work the site's page gives by the author, stating its size, its fandom, of the [text] in the [language]. */
    @Given(
        "the site {string} has the work {string} titled {string} by the author {string} named {string} in {string}, " +
            "its page stating {string}:"
    )
    fun statedWithText(
        source: String,
        work: String,
        title: String,
        key: String,
        name: String,
        language: String,
        stated: String,
        text: String,
    ) {
        firstCaptured(source, work, title, stated)
        authors.workWithText(source, work, title, key, name, language, text)
    }

    /**
     * The site's page of the work sent again, its head as it was, stating another size: the index of the list written.
     */
    @When("the site {string} tells the work {string} titled {string} anew, its page stating {string}")
    fun toldAnew(source: String, work: String, title: String, stated: String) {
        firstCaptured(source, work, title, stated)
        background.run()
    }

    @Then("the works of {string} of {int} to {int} {word} of {string} list the work {string}")
    fun listed(type: String, from: Int, to: Int, what: String, source: String, work: String) =
        assertTrue(idOf(source, work) in within(type, from, to, what, source), "$work of $from..$to $what")

    @Then("the works of {string} of {int} to {int} {word} of {string} list no work {string}")
    fun notListed(type: String, from: Int, to: Int, what: String, source: String, work: String) =
        assertTrue(idOf(source, work) !in within(type, from, to, what, source), "$work not of $from..$to $what")

    /** The works of the [source] the list of the [type] shows of [from] to [to] of its number [what]. */
    private fun within(type: String, from: Int, to: Int, what: String, source: String): List<Long> {
        val s = stores.source(source)!!
        val id = FeatureNames.numberId(s.source, s.schema.numbers.single { it.key == what })
        val page =
            items.page(type, ItemQuery(ranges = listOf("$id=$from..$to"), sources = listOf(source), limit = LISTED))
        return page.items.map { it.item }
    }

    @Then(
        "the model of the words to a character of {string} learnt how {string} counts the characters and what the " +
            "authors' other texts tell"
    )
    fun learnt(type: String, source: String) {
        val weights = stores.type(type)!!.sizes.weights()
        CharClasses.NAMES.indices.forEach { k ->
            assertNotNull(weights[CharRule.nameOf(source, k)], "how $source counts ${CharClasses.NAMES[k]}")
        }
        assertTrue(WordsPerChar.TEXT_FEATURES.any { (weights[it] ?: 0.0) != 0.0 }, "the authors' texts: $weights")
    }

    /** The explanation of the work's grade expected tells what its words, as its site states them, move it by. */
    @Then("the explanation of the work {string} of {string} tells what its {word} move it by")
    fun explained(work: String, source: String, what: String) {
        val number = FeatureNames.number(what)
        val explanation = items.getItem(source, idOf(source, work)).body!!.explanation
        val feature =
            explanation.flatMap { it.features }.singleOrNull { it.feature == number }
                ?: error("$number among ${explanation.flatMap { g -> g.features.map { it.feature } }}")
        assertTrue(feature.present && feature.labelKey.isNotBlank(), "$feature")
    }

    /**
     * The window of the pair shows the size of either work: of the first its words as its site states them, its
     * characters worked out; of the second its characters stated, its words worked out.
     */
    @Then(
        "the window of the pair of {string} of {string} and {string} of {string} of {string} shows the words of the " +
            "first and the characters of the second as their sites state them, the others worked out"
    )
    fun sizesShown(a: String, aSource: String, b: String, bSource: String, type: String) {
        val pair = duplicates.getDuplicatePair(type, aSource, idOf(aSource, a), bSource, idOf(bSource, b)).body!!
        val row = pair.rows.single { it.key == SIZE }
        val (first, second) = if (pair.first.source == aSource) row.first to row.second else row.second to row.first
        assertEquals(true, first?.words?.stated, "$row")
        assertEquals(false, first?.chars?.stated, "$row")
        assertEquals(true, second?.chars?.stated, "$row")
        assertEquals(false, second?.words?.stated, "$row")
    }

    companion object {
        /** The content type of the scenario and its sites: one states the words of a work, the other its characters. */
        const val TYPE = "sized"
        const val SITE_A = "sizeda"
        const val SITE_B = "sizedb"

        /** The works of a page of the list read: every work of the scenario's sites. */
        private const val LISTED = 200

        /** What a page states of a work's fandom. */
        private const val FANDOM = "the fandom "

        /** The row of the window of a pair of their sizes. */
        private const val SIZE = "size"
    }
}
