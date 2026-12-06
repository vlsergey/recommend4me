package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.After
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.TwoSitesPlugins.Alpha
import io.github.vlsergey.recommend4me.TwoSitesPlugins.Beta
import io.github.vlsergey.recommend4me.capture.Captures
import io.github.vlsergey.recommend4me.source.PageParser
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Duration
import java.time.Instant
import kotlin.test.assertFalse

/**
 * The pages a site's plugin keeps read again: when its way of reading them changes; when the site changed the form of
 * its pages, a page read by the way of the day it was downloaded, again only when that way is another than the one that
 * read it. And a page of a site loaded on the user's press alone, never asked for by a grade. The site "alpha" reads
 * its pages in upper case by its way 2; after the scenario it reads them as before, every page read again so.
 */
class RereadSteps(private val stores: Stores, private val captured: Captures) {
    /** Whether the scenario changed how the site reads its pages. */
    private var changed = false

    @When("the way of reading the pages of {string} changes, the pages kept read again")
    fun versioned(source: String) {
        check(source == "alpha") { "the way of reading of $source is not the scenario's" }
        changed = true
        Alpha.version = 2
        captured.reparse()
    }

    /** The site's pages read by the way 2 from the [day] on, by the way 1 before: the pages kept read again. */
    private fun reformed(source: String, day: Instant) {
        check(source == "alpha") { "the form of the pages of $source is not the scenario's" }
        changed = true
        Alpha.ways = listOf(PageParser(null, 1), PageParser(day, 2))
        captured.reparse()
    }

    @When("the site {string} changes the form of its pages from tomorrow, the pages kept read again")
    fun fromTomorrow(source: String) = reformed(source, Instant.now().plus(Duration.ofDays(1)))

    @When("the site {string} changed the form of its pages since yesterday, the pages kept read again")
    fun sinceYesterday(source: String) = reformed(source, Instant.now().minus(Duration.ofDays(1)))

    @Then("the page of the work {string} of {string} was never loaded on its own")
    fun notLoaded(work: String, source: String) {
        val id = stores.source(source)!!.items.idOf(work)!!
        assertFalse(id in Beta.refreshed, "$work of $source loaded")
    }

    @After
    fun readAsBefore() {
        if (!changed) return
        Alpha.version = 1
        Alpha.ways = null
        captured.reparse()
    }
}
