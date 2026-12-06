package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.model.AverageWork
import io.github.vlsergey.recommend4me.model.Averages
import io.github.vlsergey.recommend4me.model.NumberSpread
import io.github.vlsergey.recommend4me.model.Recommendations
import io.github.vlsergey.recommend4me.model.WorkPredictions
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The average work of a type, what the model reads of a work's missing: a training reads the one kept and counts none —
 * a number of it no work has is the model's, and the training takes seconds, not a pass over every work —; the pass of
 * the expectations counts it along and keeps it.
 */
class AverageWorkSteps(
    private val stores: Stores,
    private val plugins: Plugins,
    private val recommendations: Recommendations,
    private val workPredictions: WorkPredictions,
) {
    /** The average work the scenario noted. */
    private var noted: AverageWork? = null

    private fun basis(type: String) = AverageWork.basis(plugins, stores.type(type)!!)

    private fun kept(type: String) = stores.type(type)!!.averageWork.load(basis(type))

    /** Of none kept it counts the graded works' alone — never a pass over every work inside a training. */
    @When("the model of the grades of {string} is trained, the average work kept as it was")
    fun trained(type: String) {
        val kept = kept(type)
        inBackground { recommendations.retrain(type) }
        val after = kept(type)
        if (kept == null) assertNull(after) else assertAlike(kept, assertNotNull(after))
    }

    @Then("the average work of {string} is kept, and noted")
    fun note(type: String) {
        noted = assertNotNull(kept(type))
    }

    @When("the model of the grades of {string} is trained of the average work noted given the number {string}")
    fun probed(type: String, number: String) {
        val swept = noted!!
        val averages = swept.averages
        val numbers = averages.numbers + (number to PROBE)
        stores
            .type(type)!!
            .averageWork
            .save(
                AverageWork(Averages(averages.vectors, numbers, averages.shares), swept.pictureCenter),
                basis(type),
            )
        inBackground { recommendations.retrain(type) }
    }

    @Then("the model of the grades of {string} reads the number {string} of the average work")
    fun read(type: String, number: String) = assertEquals(PROBE, recommendations.summary(type).meta!!.numbers[number])

    /** The pass the training began, made now: it counts the average work anew, and keeps it. */
    @When("the expectations of the works of {string} are made")
    fun predicted(type: String) = inBackground { workPredictions.predictNow(type) }

    @Then("the average work kept of {string} has no number {string}")
    fun noNumber(type: String, number: String) = assertNull(kept(type)!!.averages.numbers[number])

    @Then("the average work kept of {string} is the one noted")
    fun asNoted(type: String) = assertAlike(noted!!, kept(type)!!)

    private companion object {
        /** A number of the average work no work has. */
        val PROBE = NumberSpread(42f, 1f)

        /** Two numbers alike, within the last digits of a sum taken in another order. */
        const val CLOSE = 1e-4

        /** The two average works alike. */
        fun assertAlike(a: AverageWork, b: AverageWork) {
            assertEquals(a.averages.vectors.keys, b.averages.vectors.keys)
            a.averages.vectors.forEach { (block, spread) ->
                val other = b.averages.vectors.getValue(block)
                assertTrue(abs(spread.spread - other.spread) < CLOSE, block)
                assertTrue(spread.center.indices.all { abs(spread.center[it] - other.center[it]) < CLOSE }, block)
            }
            assertEquals(a.averages.numbers.keys, b.averages.numbers.keys)
            assertEquals(a.averages.shares, b.averages.shares)
            assertEquals(a.pictureCenter?.size, b.pictureCenter?.size)
            a.pictureCenter?.let { center ->
                assertTrue(center.indices.all { abs(center[it] - b.pictureCenter!![it]) < CLOSE })
            }
        }
    }
}
