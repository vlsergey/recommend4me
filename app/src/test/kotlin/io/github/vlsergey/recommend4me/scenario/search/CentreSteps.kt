package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.fulltext.FullTextCentre
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The centre of the windows of a type, learnt anew when a search reads twice the windows it was learnt with: a type
 * begun of a few works, or a site added of another language, is to have its windows told apart by a centre of its own.
 */
class CentreSteps(private val stores: Stores, private val centres: FullTextCentres, private val tasks: Tasks) {
    /** The centre the scenario noted. */
    private var noted: FullTextCentre? = null

    private fun planned(type: String) =
        tasks.planned.any { it.work == Task(WholeKind.FIT_FULL_TEXT_CENTRE, type = type) }

    @Then("the centre of the windows of {string} is noted")
    fun note(type: String) {
        noted = centres.of(stores.type(type)!!)!!
    }

    @When("a search reads of {string} twice the windows its centre was learnt with, but one")
    fun readFewer(type: String) = centres.read(stores.type(type)!!, 2 * noted!!.corpus - 1)

    @When("a search reads of {string} twice the windows its centre was learnt with")
    fun readTwice(type: String) = centres.read(stores.type(type)!!, 2 * noted!!.corpus)

    @Then("the centre of the windows of {string} is not to be learnt anew")
    fun notDue(type: String) = assertFalse(planned(type))

    @Then("the centre of the windows of {string} is to be learnt anew")
    fun due(type: String) = assertTrue(planned(type))

    @Then("the centre of the windows of {string} is not the one noted")
    fun anew(type: String) = assertNotEquals(noted!!.key, centres.of(stores.type(type)!!)!!.key)
}
