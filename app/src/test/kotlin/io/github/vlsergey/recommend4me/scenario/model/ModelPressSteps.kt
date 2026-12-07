package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetComparison
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.ScorerChoice
import io.github.vlsergey.recommend4me.api.model.ScorerComparison
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refused
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.springframework.http.ResponseEntity

/**
 * The user's presses on the page of the models of a content type, a row of a table a press: what is pressed, of which
 * model — "grades", "interest", "<field> of <site>" — and with what value chosen. The background is not run by them:
 * the scenario says when it has run. What the page refuses is a table of the same presses, each with the status and the
 * key of the words it is refused with.
 */
class ModelPressSteps(private val model: ModelController, private val models: ModelsController) {
    /** When the comparisons pressed for by the last presses began, as each press was answered, by the comparison. */
    val started = HashMap<String, MutableList<Instant>>()

    /**
     * The presses: "fit the model" of the grades, "compare the scorers" of the grades or of interest, "compare the
     * methods" of a field, "weigh the parts" cautiously or by the best (the value), "measure the worth of the parts",
     * "choose the scorer" of the grades or of interest, "choose the method" of a field, "search the model anew" of a
     * field.
     */
    @When("the user presses on the page of the models of {string}:")
    fun presses(type: String, rows: DataTable) {
        started.clear()
        rows.asMaps().forEach { row ->
            val of = row["of"].orEmpty()
            when (val answer = act(type, row["press"].orEmpty(), of, row["value"].orEmpty())) {
                is ScorerComparison -> started.getOrPut(scorers(of)) { ArrayList() } += answer.startedAt.toInstant()
                is FacetComparison ->
                    started.getOrPut("the methods of $of") { ArrayList() } += answer.startedAt.toInstant()
            }
        }
    }

    /** Every press of the rows refused, with the status and the key of the words of the row. */
    @Then("the page of the models of {string} refuses:")
    fun refuses(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val refused =
                assertFailsWith<Refused>("$row") {
                    act(type, row["press"].orEmpty(), row["of"].orEmpty(), row["value"].orEmpty())
                }
            assertEquals(row["words"], refused.refusal.key, "$row")
            row["status"]?.let { assertEquals(it.toInt(), refused.status.value(), "$row") }
        }

    /** What the page answers the press: a comparison begun, or nothing to tell. */
    private fun act(type: String, press: String, of: String, value: String): Any? =
        when (press) {
            "fit the model" -> model.trainModel(type)
            "compare the scorers" -> ok(model.startScorerComparison(type, interest(of)))
            "show the model" -> ok(model.getModel(type))
            "weigh the parts" -> accepted(model.measureWeighing(type, value == "cautiously"))
            "measure the worth of the parts" -> accepted(model.measurePartWorth(type))
            "choose the scorer" -> chooseScorer(type, of, value)
            else -> field(of).let { (facet, source) -> ofField(type, source, facet, press, value) }
        }

    /** What the page answers a press on a field's model. */
    private fun ofField(type: String, source: String, facet: String, press: String, value: String): Any? =
        when (press) {
            "compare the methods" -> ok(models.startFacetComparison(type, source, facet))
            "show the comparison of the methods" -> models.getFacetComparison(type, source, facet)
            "choose the method" ->
                assertEquals(204, models.chooseFacetMethod(type, source, facet, MethodChoice(value)).statusCode.value())
            "search the model anew" ->
                assertEquals(204, models.searchFacetModel(type, source, facet).statusCode.value())
            else -> error("no press \"$press\" on the page of the models")
        }

    private fun chooseScorer(type: String, of: String, scorer: String) =
        if (interest(of)) assertEquals(204, model.chooseInterestScorer(type, ScorerChoice(scorer)).statusCode.value())
        else assertEquals(scorer, model.chooseScorer(type, ScorerChoice(scorer)).body!!.scorer)

    private fun <T : Any> ok(answer: ResponseEntity<T>): T {
        assertEquals(200, answer.statusCode.value())
        return answer.body!!
    }

    private fun accepted(answer: ResponseEntity<*>) = assertEquals(202, answer.statusCode.value())

    companion object {
        /** Of the grades or of interest: the model a scorer is chosen or compared of. */
        fun interest(of: String) =
            when (of) {
                "grades" -> false
                "interest" -> true
                else -> error("no scorers of \"$of\": of the grades or of interest")
            }

        /** A field of a site as the page names it, "<field> of <site>": the field and the site. */
        fun field(of: String): Pair<String, String> {
            val (facet, source) = of.split(" of ", limit = 2).also { require(it.size == 2) { "no field \"$of\"" } }
            return facet to source
        }

        /** The comparison of the scorers of the grades or of interest, as the page names it. */
        fun scorers(of: String) = if (interest(of)) "the scorers of interest" else "the scorers of the grades"
    }
}
