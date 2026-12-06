package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.model.Recommendations
import io.github.vlsergey.recommend4me.model.SweepState
import io.github.vlsergey.recommend4me.model.WorkPredictions
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskCursor
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The expectations of the works: every work scored in turns of the queue — the marked and rated, then the others — the
 * highest predicted first, from where the turn before left, a pass begun anew by a new model, the same model in turns
 * as in one go. The works of a site of their own ([SITE]): the predictions of no other scenario's are forgotten.
 */
class PredictionSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val grades: GradesController,
    private val lists: ListIndexes,
    private val recommendations: Recommendations,
    private val workPredictions: WorkPredictions,
    private val tasks: Tasks,
    private val background: HeldBackground,
) {
    /** The site's works the scenario made, by their numbers, and those of them it graded. */
    private val works = HashSet<Long>()
    private val graded = HashSet<Long>()

    /** What the works of the turns scored so far, turn by turn. */
    private val scoredSoFar = ArrayList<Int>()

    /** The pass under way before another model was trained between the turns, and the pass after. */
    private var before: SweepState? = null
    private var restarted: SweepState? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The predictions of the site's works as the index of the list holds them, written so far. */
    private fun predicted(source: String) =
        lists.of(stores.source(source)!!.type).written { ListPredictions.ofEvery(it, source) }

    /** The predictions of the site's works [ids] gone from the index of the list, as of works never predicted. */
    private fun forget(source: String, ids: Collection<Long>) {
        lists.of(stores.source(source)!!.type).written { db ->
            db.update(ITEM)
                .setNull(ITEM.PREDICTION)
                .setNull(ITEM.MODEL_INTEREST)
                .setNull(ITEM.EXPECTED)
                .where(ITEM.ITEM_KEY.`in`(ids.map { ItemKey(source, it).toString() }))
                .execute()
        }
    }

    /** Every work of the [scope] whose expectation is to be made made, a few at a time. */
    private fun allOf(type: String, scope: WorkScope, portion: Int) {
        var cursor: TaskCursor? = TaskCursor.FIRST
        while (cursor != null) cursor = workPredictions.turn(type, scope, cursor, portion)
    }

    /**
     * Every work scored again by the current model, the pass begun anew and run to its end in one turn: inside a task
     * of the queue, on its thread.
     */
    private fun inOneGo(type: String) {
        workPredictions.begin(stores.type(type)!!, "asked")
        workPredictions.predictNow(type)
    }

    /** The works of the sea graded 5, those of the land 1, and others graded not: the background made of them run. */
    @Given("the site {string} has {int} works of the sea graded 5, as many of the land graded 1 and as many not graded")
    fun works(source: String, count: Int) {
        fun work(name: String, page: String, grade: Int?) {
            val (title, tags, annotation) = page.split('|')
            siteWorks.send(source, mapOf("work" to name, "title" to title, "tags" to tags, "annotation" to annotation))
            val id = idOf(source, name)
            works += id
            if (grade != null) {
                grades.rateItem(source, id, RatingRequest(grade))
                graded += id
            }
        }
        (1..count).forEach { k ->
            work("sea$k", "Sails $k|sea,ships|Ships sail the sea to distant harbours $k||", SEA)
            work("land$k", "Fields $k|land,farms|Farmers plough the fields by the river $k||", LAND)
            work("road$k", "Roads $k|land,sea|A road runs from the farms to the harbour $k||", null)
        }
        background.run()
    }

    @When("the expectations of the works of {string} are made in one go")
    fun oneGo(type: String) = inBackground { tasks.run(Task(KeyedKind.PREDICT_WORKS)) { inOneGo(type) } }

    @Then("every work the scenario made of {string} is expected")
    fun expected(source: String) = assertEquals(works.toSet(), predicted(source).keys)

    /**
     * The pass in turns of one portion of a few works each, every turn going on from where the one before left, the
     * site's works forgotten before it; another model trained after two turns. The turns inside a task of the queue of
     * their own: none planned by them, nor any other task, runs between.
     */
    @When(
        "the expectations of the works of {string} of {string}, forgotten, are made in turns of {int} works, the " +
            "model of the grades trained again after two turns"
    )
    fun turns(type: String, source: String, portion: Int) = inBackground {
        tasks.run(Task(KeyedKind.PREDICT_WORKS)) {
            val store = stores.type(type)!!
            forget(source, works)
            workPredictions.begin(store, "asked")
            val model = store.models.trainedAt()!!
            allOf(type, WorkScope.MARKED, portion)
            var cursor: TaskCursor? = TaskCursor.FIRST
            repeat(2) {
                cursor = workPredictions.turn(type, WorkScope.OTHER, cursor!!, portion)
                scoredSoFar += store.sweep.load()!!.scored
            }
            // Another model trained: the pass under way, of the model before, begins again from the first work
            before = store.sweep.load()!!
            recommendations.retrain(type)
            assertNotEquals(model, store.models.trainedAt())
            allOf(type, WorkScope.MARKED, portion)
            workPredictions.turn(type, WorkScope.OTHER, TaskCursor.FIRST, portion)
            restarted = store.sweep.load()
            allOf(type, WorkScope.OTHER, portion)
        }
    }

    /** A pass anew: of the new model, begun since the one under way, of its first portion alone. */
    @Then(
        "every turn of {string} scored more works than the one before, the pass begun anew of the new model by its " +
            "first portion"
    )
    fun anew(type: String) {
        assertTrue(scoredSoFar.zipWithNext().all { (a, b) -> a > 0 && b > a }, "scored $scoredSoFar")
        val restarted = restarted!!
        assertEquals(stores.type(type)!!.models.trainedAt(), restarted.model)
        assertTrue(restarted.began > before!!.began, "a pass anew")
        assertTrue(restarted.scored in 1..scoredSoFar.first(), "scored ${restarted.scored}")
    }

    /** Of the works compared the graded are the training's: the others, forgotten, are expected in turns again. */
    @Then("the expectations of the works of {string} of {string} not graded are in turns of {int} works as in one go")
    fun asInOneGo(type: String, source: String, portion: Int) {
        val (again, turned) =
            inBackground {
                tasks.run(Task(KeyedKind.PREDICT_WORKS)) {
                    inOneGo(type)
                    val again = predicted(source).filterKeys { it in works && it !in graded }
                    forget(source, again.keys)
                    workPredictions.begin(stores.type(type)!!, "asked")
                    WorkScope.entries.forEach { allOf(type, it, portion) }
                    again to predicted(source).filterKeys { it in again.keys }
                }
            }
        assertEquals(again.keys, turned.keys)
        again.forEach { (id, p) ->
            assertTrue(abs(p.score - turned.getValue(id).score) < CLOSE, "$id: ${p.score} ${turned.getValue(id).score}")
        }
    }

    companion object {
        /** The site of the scenario's works. */
        const val SITE = "predictsite"

        private const val SEA = 5
        private const val LAND = 1

        /** Two expectations alike, within the last digits of a sum taken in another order. */
        private const val CLOSE = 1e-4
    }
}
