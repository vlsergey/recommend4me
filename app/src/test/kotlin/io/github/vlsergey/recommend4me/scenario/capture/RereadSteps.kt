package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.After
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.TwoSitesPlugins.Alpha
import io.github.vlsergey.recommend4me.scenario.application.ApplicationSteps
import io.github.vlsergey.recommend4me.scenario.site.SiteSource
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Duration
import java.time.Instant

/**
 * A site's plugin changed as an update of it changes it — the application started again with it: reading the pages a
 * new way, the pages it keeps read again only once they are marked unread; when the site changed the form of its pages,
 * a page read by the way of the day it was downloaded —, or failing on every page. The site "alpha" reads its pages in
 * capitals by its new way; after the scenario every plugin reads them as before.
 */
class RereadSteps(private val stores: Stores, private val application: ApplicationSteps) {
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
            "to read its pages a new way" -> alpha(source, Instant.EPOCH)
            "to read the pages downloaded from tomorrow a new way" ->
                alpha(source, Instant.now().plus(Duration.ofDays(1)))
            "to read the pages downloaded since yesterday a new way" ->
                alpha(source, Instant.now().minus(Duration.ofDays(1)))
            else -> error("no change \"$how\" of a plugin")
        }
    }

    private fun site(source: String) = stores.source(source)!!.source as SiteSource

    /** "alpha" reading the pages downloaded [from] on in capitals, as an update of its plugin: started again. */
    private fun alpha(source: String, from: Instant) {
        check(source == "alpha") { "the way of reading of $source is not the scenario's" }
        changed = true
        Alpha.capitalsFrom = from
        application.startsAgain()
    }

    /** Whatever a scenario that failed left: every site's reader mended, "alpha" reading as before. */
    @After
    fun readAsBefore() {
        stores.sources.forEach { (it.source as? SiteSource)?.failing = false }
        if (!changed) return
        Alpha.capitalsFrom = null
        changed = false
    }
}
