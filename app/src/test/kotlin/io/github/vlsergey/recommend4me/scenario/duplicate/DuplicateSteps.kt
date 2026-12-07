package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.duplicate.PairComparisonsController
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.http.ResponseEntity

/**
 * The search of the duplicates of the works and of the authors, as the user asks for it, and the models of the pairs —
 * of "works" and of "authors" — as the page of the models shows them: the plugin their chances are told by, chosen by
 * the user, fitted again at the user's asking, the plugins compared on the pairs answered.
 */
class DuplicateSteps(
    private val duplicates: DuplicatesController,
    private val authors: AuthorsController,
    private val comparisons: PairComparisonsController,
    private val background: HeldBackground,
    private val pairModels: PairModels,
    private val models: ModelsController,
) {
    /** The plugin of the pairs of works or of authors before the scenario chose one: what it chooses back. */
    private val before = HashMap<String, String?>()

    @When("the user looks for the duplicates of the {word} of {string}")
    fun search(what: String, type: String) {
        val asked =
            when (what) {
                WORKS -> duplicates.searchDuplicates(type)
                AUTHORS -> authors.searchAuthorDuplicates(type)
                else -> error("no duplicates of $what")
            }
        assertEquals(202, asked.statusCode.value())
        background.run()
    }

    private fun scorerOf(what: String, type: String) =
        when (what) {
            WORKS -> pairModels.workScorer(type)
            AUTHORS -> pairModels.authorScorer(type)
            else -> error("no pairs of $what")
        }?.id

    private fun choose(what: String, type: String, plugin: String): ResponseEntity<Unit> =
        when (what) {
            WORKS -> duplicates.choosePairMethod(type, MethodChoice(plugin))
            AUTHORS -> authors.chooseAuthorPairMethod(type, MethodChoice(plugin))
            else -> error("no pairs of $what")
        }

    @When("the user chooses the plugin {string} for the pairs of {word} of {string}")
    fun chosen(plugin: String, what: String, type: String) {
        before.putIfAbsent("$what $type", scorerOf(what, type))
        assertEquals(204, choose(what, type, plugin).statusCode.value())
        assertEquals(plugin, scorerOf(what, type))
        background.run()
    }

    @Then("choosing the plugin {string} for the pairs of {word} of {string} is refused")
    fun refused(plugin: String, what: String, type: String) =
        assertNotFound(Refusal.NO_SCORER) { choose(what, type, plugin) }

    @When("the user chooses back the plugin the pairs of {word} of {string} had")
    fun chosenBack(what: String, type: String) {
        val plugin = before.remove("$what $type") ?: return
        assertEquals(204, choose(what, type, plugin).statusCode.value())
        background.run()
    }

    @When("the user has the models of the pairs of works of {string} fitted again")
    fun fitted(type: String) {
        assertEquals(204, duplicates.fitPairModels(type).statusCode.value())
        background.run()
    }

    /**
     * The model of the pairs as the page of the models shows it, a row a fact: its "plugin", the "plugin chosen" for
     * the pairs, the "first plugin offered", whether "fitted", the words it "learnt of" (those said once at least), its
     * "concordance" of the pairs held out ("measured" or "none"), whether "out of date".
     */
    @Then("the model of the pairs of {word} of {string} shows:")
    fun model(what: String, type: String, rows: DataTable) {
        val all = models.listModels(type).body!!
        val m =
            when (what) {
                WORKS -> all.single { it.id == "pairs" }
                AUTHORS -> all.single { it.kind == ModelState.Kind.AUTHOR_PAIRS }
                else -> error("no pairs of $what")
            }
        val facts =
            mapOf(
                "plugin" to m.method.orEmpty(),
                "plugin chosen" to scorerOf(what, type).orEmpty(),
                "first plugin offered" to m.methods?.firstOrNull().orEmpty(),
                "fitted" to if (m.fittedAt != null) "yes" else "no",
                "learnt of" to m.answers.orEmpty().filterValues { it >= 1 }.keys.sorted().joinToString(", "),
                "concordance" to
                    if (m.quality?.value?.toDouble()?.let { it in 0.0..1.0 } == true) "measured" else "none",
                "out of date" to if (m.stale == true) "yes" else "no",
            )
        rows.asLists().forEach { (fact, value) ->
            assertEquals(value.orEmpty(), facts[fact] ?: error("no fact \"$fact\" of a model: $facts"), fact)
        }
    }

    /** The plugins of pairs compared on the [search] of the [type] — "pairs" of works, "authorPairs" — in the queue. */
    @When("the user compares the plugins of the {word} of {string}")
    fun compares(search: String, type: String) {
        val started =
            when (search) {
                "pairs" -> comparisons.startPairComparison(type)
                "authorPairs" -> authors.startAuthorPairComparison(type)
                else -> error("No search $search")
            }
        assertEquals(200, started.statusCode.value())
        background.run()
    }

    @Then("every plugin of the {word} of {string} is measured on the pairs answered")
    fun measured(search: String, type: String) {
        val comparison =
            when (search) {
                "pairs" -> comparisons.getPairComparison(type)
                "authorPairs" -> authors.getAuthorPairComparison(type)
                else -> error("No search $search")
            }.body!!
        assertNotNull(comparison.finishedAt, "ended")
        assertTrue(comparison.answered > 0, "answered ${comparison.answered}")
        comparison.methods.forEach { assertEquals(MethodQuality.State.DONE, it.state, "${it.method}: ${it.error}") }
    }

    private companion object {
        const val WORKS = "works"
        const val AUTHORS = "authors"
    }
}
