package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The models of a content type, a row of a table a model as the user names it — "grades", "interest", "<field> of
 * <site>", "the fields of <site>" —: how the page of the models lists it, whether the queue is to fit it again, and
 * what changed by no word of the user's that it counts — a chapter of a work the site gives anew, the vectors of the
 * works' sets made of it — till it is fitted again at a hundredth of the works it learnt of, as the page tells.
 */
class ModelTableSteps(
    private val models: ModelsController,
    private val tasks: TasksController,
    private val siteWorks: SiteWorkSteps,
) {
    /** When every model of the rows was fitted, as the scenario noted it. */
    private val fittedNoted = HashMap<String, OffsetDateTime?>()

    /** The changes counted beside every model of the rows, as the page showed them last. */
    private val countedShown = HashMap<String, Int>()

    /** The chapters the site gave anew in the scenario: each other than the one before. */
    private var given = 0

    /** The chapter of the work as the site's page gives it anew, of another text than before. */
    private fun chapterAnew(source: String, work: String) {
        given++
        val chapter = PartData("1", 0, "Chapter 1", "The chapter as told the $given time")
        siteWorks.sendChapters(source, work, listOf(chapter))
    }

    /** The site gives the chapter of the work anew, [times] times: nothing after it done. */
    @When("by no word of the user's the chapters of the work {string} of {string} change {int} time(s)")
    fun chaptersChange(work: String, source: String, times: Int) = repeat(times) { chapterAnew(source, work) }

    /**
     * The site gives the chapter of the work anew, each time counted beside the [model] the page of the models of the
     * [type] shows, till one change more fits it again.
     */
    @When(
        "by no word of the user's the chapters of the work {string} of {string} change till the model {string} of " +
            "{string} lacks one change to be fitted again"
    )
    fun tillLacking(work: String, source: String, model: String, type: String) {
        while (true) {
            val counted = listed(type, model).autoChanges ?: 0
            if (counted >= lacking(listed(type, model))) return
            chapterAnew(source, work)
            assertEquals(counted + 1, listed(type, model).autoChanges, "the chapter of $work counted beside $model")
        }
    }

    /** The changes counted beside a model one fewer than those that fit it again, as the page tells them. */
    private fun lacking(m: ModelState) = maxOf((assertNotNull(m.autoChangesDue, "the changes due of ${m.id}")) - 1, 0)

    /**
     * Every model of the rows, of the columns the row has: "fitted" (yes, no), "fitted by" its method, "setting" and
     * "settings tried" (some, none), "methods" it may learn with, when it was "fitted at" ("noted" noting it, "as
     * noted", "later than noted"), "to be fitted" by the queue (yes, no), the "changes counted" beside it (a number,
     * "noted", "as before"), whether "the change of the work's inputs" was counted or fitted it again ("counted, or
     * fitted again").
     */
    @Then("the models of {string} are:")
    fun are(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val model = row["model"].orEmpty()
            row.filterKeys { it != "model" }
                .forEach { (column, value) ->
                    val expected = value.orEmpty()
                    assertEquals(expected, column(type, model, column!!, expected), "$model")
                }
        }

    private fun column(type: String, model: String, column: String, expected: String): String =
        when (column) {
            "fitted" -> yes(listed(type, model).fittedAt != null)
            "fitted by" -> listed(type, model).method.orEmpty()
            "setting" -> some(listed(type, model).settings.isNotEmpty())
            "settings tried" -> some(listed(type, model).tried.isNotEmpty())
            "methods" -> listed(type, model).methods.orEmpty().joinToString(", ")
            "fitted at" -> fittedAt(model, listed(type, model).fittedAt)
            "to be fitted" -> yes(toBeFitted(type, model))
            "changes counted" -> counted(model, listed(type, model), expected.toIntOrNull() != null)
            "the change of the work's inputs" -> inputChange(model, listed(type, model))
            else -> error("no column \"$column\" of a model")
        }

    /** The model as the page of the models lists it; of "the fields of <site>", the first field's of the site. */
    private fun listed(type: String, model: String): ModelState {
        val listed = models.listModels(type).body!!
        return assertNotNull(
            when {
                model == GRADES -> listed.find { it.id == "grade" }
                model == "interest" -> listed.find { it.id == "interest" }
                model.startsWith(FIELDS) -> listed.find { it.source == model.removePrefix(FIELDS) }
                else -> ModelPressSteps.field(model).let { (f, s) -> listed.find { it.source == s && it.facet == f } }
            },
            "no model $model of ${listed.map { it.id }}",
        )
    }

    /** Whether the queue, as its page shows it, is to fit the model again: the work of it planned or waiting. */
    private fun toBeFitted(type: String, model: String): Boolean {
        val kind =
            when {
                model == GRADES -> TaskKind.FIT_GRADE_MODELS
                model.startsWith(FIELDS) -> TaskKind.FIT_FIELD_MODELS
                else -> error("no fitting of the model \"$model\"")
            }
        val state = tasks.getTask(kind, type, null, null, null).body?.state
        return state == QueuedTask.State.PLANNED || state == QueuedTask.State.WAITING
    }

    private fun fittedAt(model: String, now: OffsetDateTime?): String {
        if (model !in fittedNoted) {
            fittedNoted[model] = now
            return "noted"
        }
        val noted = fittedNoted.getValue(model)
        return when {
            now == noted -> "as noted"
            now != null && (noted == null || now.isAfter(noted)) -> "later than noted"
            else -> "$now, before noted"
        }
    }

    /** The changes counted beside the model: as a number, or as against those the page showed last. */
    private fun counted(model: String, m: ModelState, asNumber: Boolean): String {
        val counted = m.autoChanges ?: 0
        val before = countedShown.put(model, counted)
        return when {
            asNumber -> "$counted"
            before == null -> "noted"
            counted == before -> "as before"
            else -> "$counted, not $before"
        }
    }

    /**
     * Of a model whose fitting and changes counted were noted: an input made anew of a work it learnt of — its sets'
     * vectors, its manner — counted beside it, or — of a model they came to a hundredth of the works of — fitted it
     * again.
     */
    private fun inputChange(model: String, m: ModelState): String {
        val counted = (m.autoChanges ?: 0) > assertNotNull(countedShown[model], "the changes of $model noted")
        assertTrue(model in fittedNoted, "the fitting of $model noted")
        val fitted = m.fittedAt != null && m.fittedAt != fittedNoted[model]
        return if (counted || fitted) "counted, or fitted again" else "neither counted nor fitted again"
    }

    private fun yes(fact: Boolean) = if (fact) "yes" else "no"

    private fun some(fact: Boolean) = if (fact) "some" else "none"

    private companion object {
        const val GRADES = "grades"
        const val FIELDS = "the fields of "
    }
}
