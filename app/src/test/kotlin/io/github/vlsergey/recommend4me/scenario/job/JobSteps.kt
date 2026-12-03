package io.github.vlsergey.recommend4me.scenario.job

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.JobRequest
import io.github.vlsergey.recommend4me.api.model.JobState
import io.github.vlsergey.recommend4me.api.model.SourceMode
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.job.JobsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A site's catalogue loaded by its job, as the user starts it on the screen of the jobs, and how far it got. */
class JobSteps(private val jobs: JobsController, private val background: HeldBackground) {

    private fun status(source: String) = jobs.listJobs().body!!.single { it.source == source }

    @When("the user loads the whole catalogue of {string}")
    fun loadsWhole(source: String) {
        assertEquals(202, jobs.startJob(source, JobRequest(SourceMode.SCRAPE_ALL)).statusCode.value())
        background.run()
    }

    @When("the user loads the updates of {string}")
    fun loadsUpdates(source: String) {
        assertEquals(202, jobs.startJob(source, JobRequest(SourceMode.UPDATES)).statusCode.value())
        background.run()
    }

    @When("the user starts loading the updates of {string}")
    fun startsUpdates(source: String) {
        assertEquals(202, jobs.startJob(source, JobRequest(SourceMode.UPDATES)).statusCode.value())
    }

    @When("the user cancels the loading of {string}")
    fun cancels(source: String) {
        assertEquals(JobState.CANCELLING, jobs.cancelJob(source).body!!.state)
    }

    @Then("the loading of {string} is being cancelled")
    fun cancelling(source: String) = assertEquals(JobState.CANCELLING, status(source).state)

    @Then("the loading of {string} ended cancelled")
    fun cancelled(source: String) = assertEquals(JobState.CANCELLED, status(source).state, status(source).failure)

    @Then("the loading of {string} ended with {int} new works and no error")
    fun ended(source: String, works: Int) {
        val job = status(source)
        assertEquals(JobState.DONE, job.state, job.failure)
        assertEquals(works, job.newItems)
        assertEquals(0, job.errors)
    }

    @Then("the loading of {string} ended with {int} error(s)")
    fun endedWithErrors(source: String, errors: Int) {
        val job = status(source)
        assertEquals(JobState.DONE, job.state, job.failure)
        assertEquals(errors, job.errors)
    }

    /** The job failed, telling the failure as the code tells it: the [said] among its words. */
    @Then("the loading of {string} failed telling {string}")
    fun failed(source: String, said: String) {
        val job = status(source)
        assertEquals(JobState.FAILED, job.state)
        assertTrue(job.failure?.contains(said) == true, "${job.failure}")
    }

    /** The job ended, telling the user its message of the [key] the source declares. */
    @Then("the loading of {string} ended telling {string}")
    fun endedTelling(source: String, key: String) {
        val job = status(source)
        assertEquals(JobState.DONE, job.state, job.failure)
        assertTrue(job.messageKey?.endsWith(key) == true, "${job.messageKey}")
    }

    @Then("the catalogue of {string} is loaded whole")
    fun whole(source: String) = assertTrue(status(source).catalogue?.complete == true, "${status(source).catalogue}")
}
