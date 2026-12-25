package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetComparison
import io.github.vlsergey.recommend4me.api.model.FandomWayComparison
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.PairComparison
import io.github.vlsergey.recommend4me.api.model.ScorerComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.duplicate.PairComparisonsController
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.PlannedTask
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.universe.FandomLikenessController
import io.github.vlsergey.recommend4me.universe.withUniverses
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A comparison on the page of the models as it shows it — of the scorers of the grades or of interest, of the methods
 * of a field, of the plugins of the pairs of works, of the ways a site's fandom is read —: whether it ended, its
 * plugins in their order, each measured, waiting or failed telling why; and a comparison a stop left under way. The
 * ways a site's fandom is read are compared on the page of the type keeping the universes: "the universes' type".
 */
class ComparisonSteps(
    private val stores: Stores,
    private val presses: ModelPressSteps,
    private val model: ModelController,
    private val models: ModelsController,
    private val pairs: PairComparisonsController,
    private val fandoms: FandomLikenessController,
    private val records: QueuedTasks,
) {
    /** When the scenario's stop left a comparison under way: the one begun at the start is of after it. */
    private var stopped: Instant? = null

    /** A plugin of a comparison as its row shows it. */
    private data class Plugin(
        val name: String,
        val state: String,
        val error: String?,
        val millis: Long?,
        val measure: Any?,
    )

    /** A comparison as the page shows it, whatever it compares. */
    private data class Compared(
        val startedAt: OffsetDateTime,
        val finishedAt: OffsetDateTime?,
        val plugins: List<Plugin>,
        val works: Int? = null,
        val grades: Int? = null,
        val error: String? = null,
    )

    /** A comparison of the run before this one, under way as it stopped: kept in the queue, as a stop leaves it. */
    @Given("the comparison of the scorers of the grades of {string} a stop left under way")
    fun leftUnderWay(type: String) {
        val now = Instant.now()
        // Of a run before this one: of a number of plan below this run's first
        records.planned(
            0,
            PlannedTask(
                Task(WholeKind.COMPARE_GRADE_SCORERS, type = type),
                now,
                now,
                mapOf("asked" to 1),
                TaskPriority.ASKED,
                null,
            ),
        )
        stopped = now
    }

    /**
     * The comparison named — "the scorers of the grades", "the scorers of interest", "the methods of <field> of
     * <site>", "the plugins of the pairs", "the ways a site's fandom is read" — as the page shows it, a row a fact:
     * "ended" (yes, no), "plugins" (their names in order, none), "works" it measured on, "grades measured on" (some,
     * none), "begun at the press" and "begun after the stop" (yes), "failure tells of" (a piece of its own failure); of
     * a plugin by its name, or of "every one", its state: "waiting", "done", "measured" — done, with its quality and
     * its time —, "done or failed", "failed, telling of <a piece of its failure>".
     */
    @Then("the page of the models of {string} shows the comparison of {string}:")
    fun shows(type: String, name: String, rows: DataTable) {
        val compared = assertNotNull(compared(typeNamed(type), name), "no comparison of $name")
        rows.asLists().forEach { (fact, value) ->
            val expected = value.orEmpty()
            when (fact) {
                "ended" -> assertEquals(expected, yes(compared.finishedAt != null), fact)
                "plugins" ->
                    assertEquals(expected, compared.plugins.joinToString(", ") { it.name }.ifEmpty { "none" }, fact)
                "works" -> assertEquals(expected, "${compared.works}", fact)
                "grades measured on" -> assertEquals(expected, if ((compared.grades ?: 0) > 0) "some" else "none", fact)
                "begun at the press" -> {
                    val pressed = presses.started[name].orEmpty()
                    assertTrue(pressed.isNotEmpty(), "no press of $name")
                    assertEquals(expected, yes(pressed.all { it == compared.startedAt.toInstant() }), "$pressed")
                }
                "begun after the stop" ->
                    assertEquals(expected, yes(compared.startedAt.toInstant() >= stopped!!), "${compared.startedAt}")
                "failure tells of" ->
                    assertTrue(compared.error.orEmpty().contains(expected, ignoreCase = true), "${compared.error}")
                "every one" -> {
                    assertTrue(compared.plugins.isNotEmpty(), "no plugin compared")
                    compared.plugins.forEach { assertTrue(state(expected, it), "$expected: $it") }
                }
                else -> {
                    val plugin =
                        assertNotNull(compared.plugins.find { it.name == fact }, "$fact of ${compared.plugins}")
                    assertTrue(state(expected, plugin), "$expected: $plugin")
                }
            }
        }
    }

    private fun yes(fact: Boolean) = if (fact) "yes" else "no"

    /** The type named, "the universes' type" the one keeping the universes. */
    private fun typeNamed(type: String): String =
        if (type == UNIVERSES_TYPE) stores.withUniverses().first().type.id else type

    /** Whether the [plugin] is in the [state] named. */
    private fun state(state: String, plugin: Plugin): Boolean {
        val done = plugin.state == DONE
        val failed = plugin.state == FAILED && plugin.error != null
        return when {
            state == "waiting" -> plugin.state == "WAITING"
            state == "done" -> done
            state == "measured" -> done && plugin.millis != null && plugin.measure != null
            state == "done or failed" -> done || failed
            state.startsWith(FAILED_TELLING) ->
                failed && plugin.error!!.contains(state.removePrefix(FAILED_TELLING), ignoreCase = true)
            else -> error("no state \"$state\" of a plugin compared")
        }
    }

    private fun compared(type: String, name: String): Compared? =
        when {
            name == "the scorers of the grades" -> model.getScorerComparison(type, false).body?.let(::of)
            name == "the scorers of interest" -> model.getScorerComparison(type, true).body?.let(::of)
            name.startsWith(METHODS) ->
                ModelPressSteps.field(name.removePrefix(METHODS)).let { (facet, source) ->
                    models.getFacetComparison(type, source, facet).body?.let(::of)
                }
            name == "the plugins of the pairs" -> pairs.getPairComparison(type).body?.let(::of)
            name == "the ways a site's fandom is read" -> fandoms.getFandomWayComparison(type).body?.let(::of)
            else -> error("no comparison of \"$name\" on the page of the models")
        }

    private fun of(c: ScorerComparison) =
        Compared(
            c.startedAt,
            c.finishedAt,
            c.scorers.map { Plugin(it.scorer, it.state.name, it.error, it.millis, it.chosen) },
            grades = c.grades,
        )

    private fun of(c: FacetComparison) = Compared(c.startedAt, c.finishedAt, c.methods.map(::of), works = c.items)

    private fun of(c: PairComparison) = Compared(c.startedAt, c.finishedAt, c.methods.map(::of), works = c.answered)

    private fun of(c: FandomWayComparison) =
        Compared(
            c.startedAt,
            c.finishedAt,
            c.ways.map { Plugin(it.way.name, DONE, null, c.millis, it.first) },
            error = c.error,
        )

    private fun of(m: MethodQuality) = Plugin(m.method, m.state.name, m.error, m.millis, m.quality)

    private companion object {
        const val DONE = "DONE"
        const val FAILED = "FAILED"
        const val FAILED_TELLING = "failed, telling of "
        const val METHODS = "the methods of "
        const val UNIVERSES_TYPE = "the universes' type"
    }
}
