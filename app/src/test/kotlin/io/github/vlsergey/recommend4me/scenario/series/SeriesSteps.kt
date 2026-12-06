package io.github.vlsergey.recommend4me.scenario.series

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetRole
import io.github.vlsergey.recommend4me.api.model.SeriesRow
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.series.SeriesController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The series of the sites as their works' pages name them, and the normalized series as the list of the series shows
 * them.
 */
class SeriesSteps(
    private val captures: CaptureController,
    private val series: SeriesController,
    private val background: HeldBackground,
    private val stores: Stores,
    private val items: ItemsController,
) {
    /** The normalized series of the work [work] of [source] of the [type]; null of a work of none. */
    private fun seriesOf(type: String, source: String, work: String): Long? {
        val key = ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))
        val t = stores.type(type)!!
        return t.works.worksOf(listOf(key))[key]?.let { t.series.ofWorks(listOf(it))[it] }
    }

    @Then("the series of the work {string} of {string} of {string} has the works {string}")
    fun seriesWorks(work: String, source: String, type: String, works: String) {
        val id = assertNotNull(seriesOf(type, source, work), "the series of $work")
        val shown = series.getSeries(type, id).body!!.works.map { it.work.source to it.work.item }.toSet()
        val wanted = works.split(',').map { source to stores.source(source)!!.items.idOf(it)!! }.toSet()
        assertEquals(wanted, shown)
    }

    @When("the user takes the work {string} of {string} of {string} out of its series")
    fun takenOut(work: String, source: String, type: String) {
        val id = stores.source(source)!!.items.idOf(work)!!
        assertEquals(204, series.takeOutOfSeries(type, source, id).statusCode.value())
        background.run()
    }

    @Then("the work {string} of {string} of {string} is of no series")
    fun noSeries(work: String, source: String, type: String) = assertNull(seriesOf(type, source, work))

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun idsOf(source: String, works: String) = works.split(", ").map { idOf(source, it) }

    /** The series of the work as its screen shows it; null of a work of none. */
    private fun shownOf(source: String, work: String) = items.getItem(source, idOf(source, work)).body!!.series

    /** The other works of the series in its order, on the screen of a work: not among the works related to it. */
    @Then("the screen of the work {string} of {string} shows its series {string} of the works {string}")
    fun shown(work: String, source: String, title: String, works: String) {
        val series = assertNotNull(shownOf(source, work))
        assertEquals(title to idsOf(source, works), series.title to series.works.map { it.work.item })
        assertTrue(items.getItem(source, idOf(source, work)).body!!.related.none { it.role == FacetRole.SERIES })
    }

    @Then("the series of the work {string} of {string} shows the work {string} graded {int}")
    fun gradedIn(work: String, source: String, other: String, grade: Int) =
        assertEquals(grade, shownOf(source, work)!!.works.single { it.work.item == idOf(source, other) }.work.grade)

    /** The series' page read: its works in its order, each by the site's word alone, the page's description. */
    @Then("the screen of the work {string} of {string} shows its series of the works {string} as its page, {string}")
    fun asItsPage(work: String, source: String, works: String, description: String) {
        val series = assertNotNull(shownOf(source, work))
        assertEquals(idsOf(source, works), series.works.map { it.work.item })
        assertEquals(series.works.indices.map { it + 1 }, series.works.map { it.places.single().position })
        assertTrue(series.works.all { it.bySite && !it.said })
        val site = series.sites.single()
        assertEquals(description to true, site.description to site.seen)
    }

    @Then("the screen of the work {string} of {string} shows no series")
    fun noneShown(work: String, source: String) = assertNull(shownOf(source, work))

    /** A work met of the series after its page was read: the page to be visited again, till it is. */
    @Then("the page of the series of the work {string} of {string} is to be visited again")
    fun stale(work: String, source: String) = assertEquals(true, shownOf(source, work)!!.sites.single().stale)

    @Then("the page of the series of the work {string} of {string} is read as it is")
    fun fresh(work: String, source: String) = assertEquals(false, shownOf(source, work)!!.sites.single().stale)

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
