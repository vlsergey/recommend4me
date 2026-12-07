package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import kotlin.test.assertEquals

/**
 * A site's tags described by the site: one not described yet asked of the browser — the one queue of the pages the
 * application wants of the site — as a page of the site sent hands the browser the oldest few requests of its site;
 * described by what the site answers, a page the extension sends.
 */
class TagDescriptionSteps(private val siteWorks: SiteWorkSteps) {
    /**
     * The pages of the descriptions of the tags of [source] the browser was asked for after the works sent last: of the
     * site's tags [names] in this order, the first by its form; "none" of none.
     */
    @Then("the browser was asked the descriptions of the tags of {string}: {string}")
    fun asked(source: String, names: String) {
        val own = if (names == "none") emptyList() else names.split(", ")
        val asked = siteWorks.answered.flatMap { it.wanted.orEmpty() }.filter { it.url.startsWith(describing(source)) }
        assertEquals(own.map { describing(source) + it }, asked.map { it.url })
        asked.firstOrNull()?.let { assertEquals(mapOf("tag" to own.first()), it.form) }
    }

    private fun describing(source: String) = "https://$source.example/tags/"

    companion object {
        /** The site of the scenario: a capture hands the browser the oldest requests of its site, its own alone. */
        const val SITE = "descsite"
    }
}
