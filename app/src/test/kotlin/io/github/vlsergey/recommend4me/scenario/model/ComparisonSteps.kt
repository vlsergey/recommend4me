package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ScorerQuality
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.PairComparisonsController
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.universe.FandomLikenessController
import io.github.vlsergey.recommend4me.universe.withUniverses
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The comparisons of the plugins on the page of the models — of a field's methods, of the scorers of the grades — begun
 * by the user and measured in the queue, or begun anew at a start after a stop left one under way; and how each ended
 * as the page shows it: every plugin of a comparison — of these, of the pairs of works — failed, or the comparison of
 * the ways a site's fandom is read, telling the database's word.
 */
class ComparisonSteps(
    private val stores: Stores,
    private val models: ModelsController,
    private val model: ModelController,
    private val pairs: PairComparisonsController,
    private val fandoms: FandomLikenessController,
    private val background: HeldBackground,
    private val records: QueuedTasks,
) {
    /** When the scenario's stop left a comparison under way: the one begun at the start is of after it. */
    private var stopped: Instant? = null

    /** When the comparison the user pressed for began. */
    private var started: Instant? = null

    /** The content type of a site. */
    private fun typeOf(source: String): String = stores.source(source)!!.type

    @When("the user compares the methods of the field {string} of {string}")
    fun comparesField(facet: String, source: String) {
        assertEquals(200, models.startFacetComparison(typeOf(source), source, facet).statusCode.value())
        background.run()
    }

    @When("the user compares the scorers of the grades of {string}")
    fun comparesScorers(type: String) {
        assertEquals(200, model.startScorerComparison(type, false).statusCode.value())
        background.run()
    }

    /** Pressed again while the first is under way: answered as it stands, not begun again. */
    @When("the user compares the scorers of the grades of {string} twice, the second press answered by the first")
    fun comparesTwice(type: String) {
        val begun = model.startScorerComparison(type, false).body!!
        assertEquals(begun.startedAt, model.startScorerComparison(type, false).body!!.startedAt)
        started = begun.startedAt.toInstant()
        background.run()
    }

    @Then("the scorers of the grades of {string} were compared as begun, every one measured on its grades and timed")
    fun compared(type: String) {
        val comparison = model.getScorerComparison(type, false).body!!
        assertEquals(started, comparison.startedAt.toInstant())
        assertNotNull(comparison.finishedAt, "ended")
        assertTrue(comparison.grades > 0, "measured on ${comparison.grades} grades")
        assertTrue(comparison.scorers.size > 1, "${comparison.scorers.map { it.scorer }}")
        comparison.scorers.forEach {
            assertEquals(ScorerQuality.State.DONE, it.state, "${it.scorer}: ${it.error}")
            assertTrue(it.chosen != null && it.millis != null, "${it.scorer}: ${it.chosen}")
        }
    }

    /** A comparison of the run before this one, under way as it stopped: kept in the queue, as a stop leaves it. */
    @Given("the comparison of the scorers of the grades of {string} a stop left under way")
    fun leftUnderWay(type: String) {
        val now = Instant.now()
        // Of a run before this one: of a number of plan below this run's first
        records.planned(
            Task(WholeKind.COMPARE_GRADE_SCORERS, type = type),
            0,
            now,
            now,
            mapOf("asked" to 1),
            TaskPriority.ASKED,
            null,
        )
        stopped = now
    }

    @Then("the scorers of the grades of {string} were compared anew, every one measured, the comparison kept")
    fun comparedAnew(type: String) {
        val comparison = model.getScorerComparison(type, false).body!!
        assertTrue(comparison.startedAt.toInstant() >= stopped!!, "begun at ${comparison.startedAt}, after the stop")
        assertNotNull(comparison.finishedAt, "ended")
        assertTrue(comparison.scorers.isNotEmpty())
        comparison.scorers.forEach { assertEquals(ScorerQuality.State.DONE, it.state, "${it.scorer}: ${it.error}") }
    }

    @Then("every method of the field {string} of {string} failed, telling of the table {string}")
    fun fieldFailed(facet: String, source: String, table: String) {
        val comparison = models.getFacetComparison(typeOf(source), source, facet).body!!
        assertNotNull(comparison.finishedAt, "ended")
        failed(comparison.methods, table)
    }

    @Then("every scorer of the grades of {string} failed, telling of the table {string}")
    fun scorersFailed(type: String, table: String) {
        val comparison = model.getScorerComparison(type, false).body!!
        assertNotNull(comparison.finishedAt, "ended")
        assertTrue(comparison.scorers.isNotEmpty())
        comparison.scorers.forEach {
            assertEquals(ScorerQuality.State.FAILED, it.state, it.scorer)
            assertTrue(it.error.orEmpty().contains(table, ignoreCase = true), "${it.scorer}: ${it.error}")
        }
    }

    @Then("every plugin of the pairs of {string} failed, telling of the table {string}")
    fun pairsFailed(type: String, table: String) {
        val comparison = pairs.getPairComparison(type).body!!
        assertNotNull(comparison.finishedAt, "ended")
        failed(comparison.methods, table)
    }

    @Then("the comparison of the ways a site's fandom is read failed, telling of the table {string}")
    fun waysFailed(table: String) {
        val comparison = fandoms.getFandomWayComparison(stores.withUniverses().first().type.id).body!!
        assertNotNull(comparison.finishedAt, "ended")
        assertTrue(comparison.ways.isEmpty(), "${comparison.ways}")
        assertTrue(comparison.error.orEmpty().contains(table, ignoreCase = true), "${comparison.error}")
    }

    /** Every method of a comparison failed, its failure telling of the [table]. */
    private fun failed(methods: List<MethodQuality>, table: String) {
        assertTrue(methods.isNotEmpty())
        methods.forEach {
            assertEquals(MethodQuality.State.FAILED, it.state, it.method)
            assertTrue(it.error.orEmpty().contains(table, ignoreCase = true), "${it.method}: ${it.error}")
        }
    }
}
