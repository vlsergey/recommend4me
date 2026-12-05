package io.github.vlsergey.recommend4me.scenario.page

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.page.PagesController
import kotlin.test.assertEquals

/**
 * What the extension shows on an author's own page of a site: the site's counts of the author's works, each told
 * against the works the source keeps of the author.
 */
class AuthorCountSteps(private val pages: PagesController) {

    /** [expected]: every count the page places, "<role> <what the site said> kept <what the source keeps>". */
    @Then("the page {string} counts the author's works {string}")
    fun counts(url: String, expected: String) {
        val counts = pages.getPage(url).body!!.authorCounts.orEmpty()
        assertEquals(expected, counts.joinToString(", ") { "${it.role.value} ${it.seen} kept ${it.kept}" })
    }

    /**
     * [expected]: every count the page places as the site said it, "<role> <count>" — of an author whose works the
     * scenarios of other pages keep too.
     */
    @Then("the page {string} counts the author's works {string} as the site said")
    fun said(url: String, expected: String) {
        val counts = pages.getPage(url).body!!.authorCounts.orEmpty()
        assertEquals(expected, counts.joinToString(", ") { "${it.role.value} ${it.seen}" })
    }
}
