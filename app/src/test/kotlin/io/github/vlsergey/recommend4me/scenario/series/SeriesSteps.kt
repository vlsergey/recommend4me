package io.github.vlsergey.recommend4me.scenario.series

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.SeriesRow
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.series.SeriesController
import kotlin.test.assertEquals

/**
 * The series of the sites as their works' pages name them, and the normalized series as the list of the series shows
 * them.
 */
class SeriesSteps(
    private val captures: CaptureController,
    private val series: SeriesController,
    private val background: HeldBackground,
) {
    /** The series of the [type] titled [title] the list shows, of works alone on [minAloneSites] sites at least. */
    private fun listed(type: String, title: String, minAloneSites: Int = 0): SeriesRow? =
        series.listSeries(type, title, null, null, null, null, 0, minAloneSites, 0, PAGE).body!!.series.singleOrNull {
            it.title == title
        }

    /** Works of the site [source], each its page naming the series [title]: "<work>,<work>". */
    @Given("the site {string} has the works {string} of the series {string}")
    fun works(source: String, works: String, title: String) {
        works.split(',').forEach { work ->
            captures.capturePage(
                CaptureRequest("https://$source.example/work/$work", "$work|$title, $work||A tale||$title")
            )
        }
        background.run()
    }

    @Then("the series {string} of {string} has on {string} {int} work(s) alone of {int}")
    fun alone(title: String, type: String, source: String, alone: Int, works: Int) {
        val site = listed(type, title)!!.sites.single { it.source == source }
        assertEquals(works to alone, site.works to site.alone)
    }

    @Then("the series {string} of {string} is listed of {int} site(s) with works alone, not of {int}")
    fun filtered(title: String, type: String, sites: Int, more: Int) {
        assertEquals(title, listed(type, title, sites)?.title)
        assertEquals(null, listed(type, title, more))
    }

    private companion object {
        /** The series of one page asked: more than a scenario makes of one title. */
        const val PAGE = 50
    }
}
