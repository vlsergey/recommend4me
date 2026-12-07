package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.model.AverageWork
import io.github.vlsergey.recommend4me.model.Averages
import io.github.vlsergey.recommend4me.model.NumberSpread
import io.github.vlsergey.recommend4me.model.Recommendations
import io.github.vlsergey.recommend4me.model.SweepState
import io.github.vlsergey.recommend4me.model.WorkPredictions
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskCursor
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.wholly
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/**
 * The training and the expectations of the works apart, as the queue does them: a training reads the average work kept
 * — what the model reads of a work's missing — and counts none; the expectations score every work in turns — the marked
 * and rated, then the others — the highest predicted first, from where the turn before left, count the average work
 * along and keep it, and begin a pass anew by a new model. The works of a site of their own ([SITE]): the predictions
 * of no other scenario's are forgotten.
 */
class PredictionSteps(
    private val stores: Stores,
    private val plugins: Plugins,
    private val lists: ListIndexes,
    private val recommendations: Recommendations,
    private val workPredictions: WorkPredictions,
    private val tasks: Tasks,
) {
    /** The average work kept before the last training, and the one noted before it was given a number of its own. */
    private var beforeTraining: AverageWork? = null
    private var noted: AverageWork? = null

    /** What the works of the turns scored so far, turn by turn. */
    private val scoredSoFar = ArrayList<Int>()

    /** The pass under way before another model was trained between the turns, and the pass after. */
    private var before: SweepState? = null
    private var restarted: SweepState? = null

    private fun basis(type: String) = AverageWork.basis(plugins, stores.type(type)!!)

    private fun kept(type: String) = stores.type(type)!!.averageWork.load(basis(type))

    /** Every work of the site, by its number. */
    private fun works(source: String): Set<Long> = wholly {
        stores.source(source)!!.items.keys(it)
    }
        .mapTo(HashSet()) { it.id }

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

    /**
     * The works of the queue, one after another, a row a work: "train the model of the grades"; "train the model of the
     * grades, the average work given a number of its own" — the average work kept noted first —; "make the
     * expectations", the pass the training began; "make the expectations in one go".
     */
    @When("the queue of {string} does:")
    fun does(type: String, works: List<String>) = works.forEach { work ->
        when (work) {
            "train the model of the grades" -> {
                beforeTraining = kept(type)
                inBackground { recommendations.retrain(type) }
            }
            "train the model of the grades, the average work given a number of its own" -> probed(type)
            "make the expectations" -> inBackground { workPredictions.predictNow(type) }
            "make the expectations in one go" ->
                inBackground { tasks.run(Task(KeyedKind.PREDICT_WORKS)) { inOneGo(type) } }
            else -> error("no work \"$work\" of the queue")
        }
    }

    private fun probed(type: String) {
        val swept = assertNotNull(kept(type), "no average work kept")
        noted = swept
        val averages = swept.averages
        val numbers = averages.numbers + (OWN to PROBE)
        stores
            .type(type)!!
            .averageWork
            .save(
                AverageWork(Averages(averages.vectors, numbers, averages.shares), swept.pictureCenter),
                basis(type),
            )
        inBackground { recommendations.retrain(type) }
    }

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
            forget(source, works(source))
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

    /**
     * What the expectations of the type are, a row a fact: "works expected of <site>" ("every one"); "the average work
     * kept" ("as before the training", "as noted before its number of its own"); "its number of its own read by the
     * model", "its number of its own kept" (yes, no); "the turns" ("each scoring more than the one before, begun anew
     * by the new model"); "not graded of <site>, in turns of <n> works" ("as in one go").
     */
    @Then("the expectations of {string} are:")
    fun are(type: String, facts: Map<String, String>) = facts.forEach { (fact, expected) ->
        val told =
            when {
                fact.startsWith(EXPECTED) -> expected(fact.removePrefix(EXPECTED))
                fact == "the average work kept" -> averageKept(type)
                fact == "its number of its own read by the model" ->
                    yes(recommendations.summary(type).meta!!.numbers[OWN] == PROBE)
                fact == "its number of its own kept" -> yes(kept(type)!!.averages.numbers[OWN] != null)
                fact == "the turns" -> turns(type)
                fact.startsWith(NOT_GRADED) -> {
                    val (source, turns) = fact.removePrefix(NOT_GRADED).split(", in turns of ")
                    inTurns(type, source, turns.removeSuffix(" works").toInt())
                }
                else -> error("no fact \"$fact\" of the expectations")
            }
        assertEquals(expected, told, fact)
    }

    private fun expected(source: String): String {
        val missing = works(source) - predicted(source).keys
        return if (missing.isEmpty()) "every one" else "but $missing"
    }

    private fun averageKept(type: String): String {
        val kept = kept(type)
        return when {
            noted != null && alike(noted!!, kept) -> "as noted before its number of its own"
            alike(beforeTraining, kept) -> "as before the training"
            else -> "changed"
        }
    }

    /** A pass anew: of the new model, begun since the one under way, of its first portion alone. */
    private fun turns(type: String): String {
        val restarted = restarted!!
        val growing = scoredSoFar.zipWithNext().all { (a, b) -> a > 0 && b > a }
        val anew =
            stores.type(type)!!.models.trainedAt() == restarted.model &&
                restarted.began > before!!.began &&
                restarted.scored in 1..scoredSoFar.first()
        return if (growing && anew) "each scoring more than the one before, begun anew by the new model"
        else "scored $scoredSoFar, ${this.before} then $restarted"
    }

    /** Of the works compared the graded are the training's: the others, forgotten, are expected in turns again. */
    private fun inTurns(type: String, source: String, portion: Int): String {
        val graded = stores.source(source)!!.ratings.ofItems(works(source)).mapTo(HashSet()) { it.itemId }
        val (again, turned) =
            inBackground {
                tasks.run(Task(KeyedKind.PREDICT_WORKS)) {
                    inOneGo(type)
                    val again = predicted(source).filterKeys { it !in graded }
                    forget(source, again.keys)
                    workPredictions.begin(stores.type(type)!!, "asked")
                    WorkScope.entries.forEach { allOf(type, it, portion) }
                    again to predicted(source).filterKeys { it in again.keys }
                }
            }
        val alike =
            again.isNotEmpty() &&
                again.keys == turned.keys &&
                again.all { (id, p) -> abs(p.score - turned.getValue(id).score) < CLOSE }
        return if (alike) "as in one go" else "$turned, in one go $again"
    }

    private fun yes(fact: Boolean) = if (fact) "yes" else "no"

    companion object {
        /** The site of the scenario's works. */
        const val SITE = "predictsite"

        /** The number of the average work's own, no work has. */
        private const val OWN = "probe"
        private val PROBE = NumberSpread(42f, 1f)

        private const val EXPECTED = "works expected of "
        private const val NOT_GRADED = "not graded of "

        /** Two numbers alike, within the last digits of a sum taken in another order. */
        private const val CLOSE = 1e-4

        /** The two average works alike, none alike none. */
        private fun alike(a: AverageWork?, b: AverageWork?): Boolean {
            if (a == null || b == null) return a == b
            val vectors =
                a.averages.vectors.keys == b.averages.vectors.keys &&
                    a.averages.vectors.all { (block, spread) ->
                        val other = b.averages.vectors.getValue(block)
                        abs(spread.spread - other.spread) < CLOSE &&
                            spread.center.indices.all { abs(spread.center[it] - other.center[it]) < CLOSE }
                    }
            val pictures =
                a.pictureCenter?.size == b.pictureCenter?.size &&
                    a.pictureCenter?.let { c -> c.indices.all { abs(c[it] - b.pictureCenter!![it]) < CLOSE } } != false
            return vectors &&
                pictures &&
                a.averages.numbers.keys == b.averages.numbers.keys &&
                a.averages.shares == b.averages.shares
        }
    }
}
