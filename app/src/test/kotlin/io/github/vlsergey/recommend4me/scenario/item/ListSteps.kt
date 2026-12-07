package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import kotlin.random.Random
import kotlin.test.assertEquals

/**
 * The list of a content type as the user reads it, and the works of a site of many: each a page of the site the
 * extension sends.
 */
class ListSteps(
    private val siteWorks: SiteWorkSteps,
    private val captures: CaptureController,
    private val items: ItemsController,
) {
    /** The titles of the works the scenario's site was given, by their ids on the site. */
    private val titles = HashMap<String, String>()

    private fun capture(source: String, work: String, title: String) {
        titles[work] = title
        // Its description of the title's words: what the search of the duplicates compares of a site of so many
        siteWorks.send(source, mapOf("work" to work, "title" to title, "annotation" to "A tale of $title"))
    }

    /** A word of letters alone of the number [n]: the words of a title as the encoder of the tests reads them. */
    private fun word(n: Int): String =
        generateSequence(n) { (it / LETTERS).takeIf { rest -> rest > 0 } }
            .map { 'a' + it % LETTERS }
            .joinToString("")
            .replaceFirstChar(Char::uppercase)

    /** Works "m1" to "m[count]", each titled by three words of a vocabulary of its own, drawn the same every run. */
    @Given("the site {string} has {int} works, each titled by words of its own")
    fun many(source: String, count: Int) {
        val random = Random(SEED)
        (1..count).forEach { k ->
            capture(source, "m$k", (1..TITLE_WORDS).joinToString(" ") { word(random.nextInt(VOCABULARY)) })
        }
    }

    @Given("the site {string} has the work {string} titled as its work {string}")
    fun titledAs(source: String, work: String, other: String) = capture(source, work, titles.getValue(other))

    /** The total of the list as its first page tells it: every work the index of the list holds. */
    @Then("the list of {string} holds {int} works")
    fun holds(type: String, count: Int) = assertEquals(count, items.page(type, ItemQuery()).total)

    companion object {
        /**
         * The content type of the scenario of a site of more works than a portion and its site
         * ([io.github.vlsergey.recommend4me.SitePlugins]): its works in no other scenario's list or search.
         */
        const val TYPE = "massed"
        const val SITE = "masseda"

        private const val LETTERS = 26
        private const val TITLE_WORDS = 3
        private const val VOCABULARY = 20_000

        /** The draws of the titles: the same every run. */
        private const val SEED = 2026_12_03
    }
}
