package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.model.ModelAutoChanges
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.setvector.SiteItemSetVectorChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.springframework.context.ApplicationEventPublisher

/**
 * What changes the models of the fields and of the grades learn from by no word of the user's — a chapter of a work the
 * user rated, its sets' vectors — counted beside the model, the model fitted again once the changes are a hundredth of
 * the works it learnt of, the count let go then; told as the sites' reading tells it, by its events.
 */
class AutoChangeSteps(
    private val stores: Stores,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
) {
    private fun typeOf(source: String) = stores.typeOf(source)

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun fields(source: String) = Task(WholeKind.FIT_FIELD_MODELS, type = typeOf(source).id)

    private fun grades(source: String) = Task(WholeKind.FIT_GRADE_MODELS, type = typeOf(source).id)

    private fun counted(source: String, model: String) = typeOf(source).autoChanges.of(model)?.changes

    @Given("the models of the fields of {string} learnt of {int} works")
    fun fieldsLearnt(source: String, works: Int) =
        typeOf(source).autoChanges.learnt(ModelAutoChanges.fields(source), works)

    @Given("the model of the grades of the works of {string} learnt of {int} grades")
    fun gradesLearnt(source: String, grades: Int) = typeOf(source).autoChanges.learnt(ModelAutoChanges.GRADES, grades)

    @When("a chapter of the work {string} of {string} changes {int} time(s)")
    fun chapter(work: String, source: String, times: Int) =
        repeat(times) { events.publishEvent(SiteItemChapterChangeEvent(source, listOf(idOf(source, work)))) }

    @When("the vectors of {int} sets of the works of {string} change")
    fun sets(count: Int, source: String) = events.publishEvent(SiteItemSetVectorChangeEvent(typeOf(source).id, count))

    @Then("the models of the fields of {string} are not to be fitted, {int} changes counted")
    fun fieldsWait(source: String, changes: Int) {
        assertFalse(tasks.due(fields(source)))
        assertEquals(changes, counted(source, ModelAutoChanges.fields(source)))
    }

    @Then("the models of the fields of {string} are to be fitted")
    fun fieldsDue(source: String) = assertTrue(tasks.due(fields(source)))

    @Then("the models of the fields of {string} count no change")
    fun fieldsLetGo(source: String) = assertEquals(0, counted(source, ModelAutoChanges.fields(source)))

    @Then("the model of the grades of the works of {string} is not to be fitted")
    fun gradesWait(source: String) = assertFalse(tasks.due(grades(source)))

    @Then("the model of the grades of the works of {string} is to be fitted")
    fun gradesDue(source: String) = assertTrue(tasks.due(grades(source)))

    @Then("the model of the grades of the works of {string} counts no change")
    fun gradesLetGo(source: String) = assertEquals(0, counted(source, ModelAutoChanges.GRADES))
}
