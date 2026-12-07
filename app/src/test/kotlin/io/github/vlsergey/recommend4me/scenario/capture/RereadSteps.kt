package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.After
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.TwoSitesPlugins.Alpha
import io.github.vlsergey.recommend4me.TwoSitesPlugins.Beta
import io.github.vlsergey.recommend4me.capture.Captures
import io.github.vlsergey.recommend4me.scenario.site.SiteSource
import io.github.vlsergey.recommend4me.source.PageParser
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Duration
import java.time.Instant
import kotlin.test.assertFalse

/**
 * A site's plugin changed as an update of it changes it: reading the pages a new way — the pages it keeps read again;
 * when the site changed the form of its pages, a page read by the way of the day it was downloaded, again only when
 * that way is another than the one that read it —, or failing on every page. The site "alpha" reads its pages in upper
 * case by its way 2; after the scenario every plugin reads them as before, every page read again so. And a page of a
 * site loaded on the user's press alone, never asked for by a grade.
 */
class RereadSteps(private val stores: Stores, private val captured: Captures) {
    /** Whether the scenario changed how "alpha" reads its pages. */
    private var changed = false

    /**
     * The plugin of the site changed: "to fail on every page", "back" as it was, "to read its pages a new way", "to
     * read the pages downloaded from tomorrow a new way", "to read the pages downloaded since yesterday a new way".
     */
    @When("the plugin of {string} is changed {}")
    fun changed(source: String, how: String) {
        when (how) {
            "to fail on every page" -> site(source).failing = true
            "back" -> site(source).failing = false
            "to read its pages a new way" -> alpha(source) { Alpha.version = 2 }
            "to read the pages downloaded from tomorrow a new way" ->
                alpha(source) { Alpha.ways = waysFrom(Instant.now().plus(Duration.ofDays(1))) }
            "to read the pages downloaded since yesterday a new way" ->
                alpha(source) { Alpha.ways = waysFrom(Instant.now().minus(Duration.ofDays(1))) }
            else -> error("no change \"$how\" of a plugin")
        }
    }

    private fun site(source: String) = stores.source(source)!!.source as SiteSource

    /** The pages read by the way 2 from the [day] on, by the way 1 before. */
    private fun waysFrom(day: Instant) = listOf(PageParser(null, 1), PageParser(day, 2))

    /** The way of reading of "alpha" changed by [change], the pages kept read again. */
    private fun alpha(source: String, change: () -> Unit) {
        check(source == "alpha") { "the way of reading of $source is not the scenario's" }
        changed = true
        change()
        captured.reparse()
    }

    @Then("the site {string} was never asked for the page of the work {string}")
    fun notLoaded(source: String, work: String) {
        val id = stores.source(source)!!.items.idOf(work)!!
        assertFalse(id in Beta.refreshed, "$work of $source loaded")
    }

    /** Whatever a scenario that failed left: every site's reader mended, "alpha" reading as before. */
    @After
    fun readAsBefore() {
        stores.sources.forEach { (it.source as? SiteSource)?.failing = false }
        if (!changed) return
        Alpha.version = 1
        Alpha.ways = null
        captured.reparse()
    }
}
