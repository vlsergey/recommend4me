package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.model.ModelAutoChanges
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.setvector.SiteItemSetVectorChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.springframework.context.ApplicationEventPublisher

/**
 * The models of a content type, a row of a table a model as the user names it — "grades", "interest", "<field> of
 * <site>", "the fields of <site>" —: how the page of the models lists it, whether the queue is to fit it again, and
 * what changed by no word of the user's that it counts — a chapter of a work, the vectors of the works' sets — till it
 * is fitted again at a hundredth of the works it learnt of.
 */
class ModelTableSteps(
    private val stores: Stores,
    private val models: ModelsController,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
) {
    /** The date a field's model held its inputs as of, as the scenario noted it. */
    private var inputsNoted: Instant? = null

    private fun type(type: String): TypeStore = stores.type(type) ?: error("no type $type")

    /** What a model of the page counts its changes by: the model of the grades, or the fields' models of a site. */
    private fun counted(model: String) =
        when {
            model == GRADES -> ModelAutoChanges.GRADES
            model.startsWith(FIELDS) -> ModelAutoChanges.fields(model.removePrefix(FIELDS))
            else -> error("no changes counted of the model \"$model\"")
        }

    /** The works every model of the rows learnt of, as of its last fitting: what its changes are counted against. */
    @Given("the models of {string} have learnt of:")
    fun learnt(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            type(type).autoChanges.learnt(counted(row["model"].orEmpty()), row["works"].orEmpty().toInt())
        }

    /**
     * What changes of the works of the site by no word of the user's, as the site's reading and the background tell it:
     * "a chapter" of a work, as many times as the row says, or "the vectors of their sets", as many of them.
     */
    @When("by no word of the user's the works of {string} change:")
    fun changed(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val times = row["times"].orEmpty().toInt()
            when (row["change"]) {
                "a chapter" -> {
                    val work = row["work"].orEmpty()
                    val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
                    repeat(times) { events.publishEvent(SiteItemChapterChangeEvent(source, listOf(id))) }
                }
                "the vectors of their sets" ->
                    events.publishEvent(SiteItemSetVectorChangeEvent(stores.typeOf(source).id, times))
                else -> error("no change \"${row["change"]}\"")
            }
        }

    /**
     * Every model of the rows, of the columns the row has: "fitted" (yes, no), "fitted by" its method, "setting" and
     * "settings tried" (some, none), "methods" it may learn with, "calibration" of a field (read, not read), its
     * "inputs" as of a date ("noted" noting it, "as noted", "later than noted"), "to be fitted" by the queue (yes, no),
     * "changes counted".
     */
    @Then("the models of {string} are:")
    fun are(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val model = row["model"].orEmpty()
            row.filterKeys { it != "model" }
                .forEach { (column, value) -> assertEquals(value.orEmpty(), column(type, model, column!!), "$model") }
        }

    private fun column(type: String, model: String, column: String): String =
        when (column) {
            "fitted" -> yes(listed(type, model).fittedAt != null)
            "fitted by" -> listed(type, model).method.orEmpty()
            "setting" -> some(listed(type, model).settings.isNotEmpty())
            "settings tried" -> some(listed(type, model).tried.isNotEmpty())
            "methods" -> listed(type, model).methods.orEmpty().joinToString(", ")
            "calibration" -> calibration(model)
            "inputs" -> inputs(model)
            "to be fitted" -> yes(tasks.due(fitting(type, model)))
            "changes counted" -> type(type).autoChanges.of(counted(model))?.changes?.toString() ?: "none"
            else -> error("no column \"$column\" of a model")
        }

    /** The model as the page of the models lists it. */
    private fun listed(type: String, model: String): ModelState {
        val listed = models.listModels(type).body!!
        return assertNotNull(
            when (model) {
                GRADES -> listed.find { it.id == "grade" }
                "interest" -> listed.find { it.id == "interest" }
                else -> ModelPressSteps.field(model).let { (f, s) -> listed.find { it.source == s && it.facet == f } }
            },
            "no model $model of ${listed.map { it.id }}",
        )
    }

    /** The work of the queue fitting the model again. */
    private fun fitting(type: String, model: String) =
        when {
            model == GRADES -> Task(WholeKind.FIT_GRADE_MODELS, type = type)
            model.startsWith(FIELDS) -> Task(WholeKind.FIT_FIELD_MODELS, type = type)
            else -> error("no fitting of the model \"$model\"")
        }

    private fun calibration(model: String): String {
        val (facet, source) = ModelPressSteps.field(model)
        val kept = assertNotNull(stores.source(source)!!.suggestions.scoring(facet), "the model of $model")
        return when {
            kept.calibration != null -> "read"
            kept.unread -> "not read"
            else -> "none"
        }
    }

    private fun inputs(model: String): String {
        val (facet, source) = ModelPressSteps.field(model)
        val now = assertNotNull(stores.source(source)!!.facetDates.of(facet)?.inputsAt, "the inputs of $model")
        val noted = inputsNoted
        return when {
            noted == null -> {
                inputsNoted = now
                "noted"
            }
            now == noted -> "as noted"
            now.isAfter(noted) -> "later than noted"
            else -> "$now, before noted"
        }
    }

    private fun yes(fact: Boolean) = if (fact) "yes" else "no"

    private fun some(fact: Boolean) = if (fact) "some" else "none"

    private companion object {
        const val GRADES = "grades"
        const val FIELDS = "the fields of "
    }
}
