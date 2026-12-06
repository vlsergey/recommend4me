package io.github.vlsergey.recommend4me.scenario.job

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.JobRequest
import io.github.vlsergey.recommend4me.api.model.JobState
import io.github.vlsergey.recommend4me.api.model.SourceMode as AskedMode
import io.github.vlsergey.recommend4me.job.Jobs
import io.github.vlsergey.recommend4me.job.JobsController
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * A site's job started and what the application remembers of it: one job of a source at a time, none of a mode the
 * source has not; a job of the whole catalogue remembered running till its end — a start goes on with it — unless the
 * user stopped it; a job of the updates not remembered.
 */
class JobStartSteps(
    private val stores: Stores,
    private val jobs: Jobs,
    private val api: JobsController,
    private val settings: Settings,
) {
    /** Started, not run: a job runs in the background, here when the scenario runs it. */
    @When("the user starts loading the whole catalogue of {string}")
    fun startsWhole(source: String) {
        assertEquals(202, api.startJob(source, JobRequest(AskedMode.SCRAPE_ALL)).statusCode.value())
    }

    @Then("the loading of {string} is running")
    fun running(source: String) =
        assertEquals(JobState.RUNNING, api.listJobs().body!!.single { it.source == source }.state)

    @Then("no loading of the updates of {string} can be started")
    fun refused(source: String) = assertFalse(jobs.start(source, SourceMode.UPDATES))

    @Then("the loading of {string} is to go on after a start")
    fun remembered(source: String) = assertEquals(SourceMode.SCRAPE_ALL, jobs.resumable(source))

    @Then("the loading of {string} is not to go on after a start")
    fun forgotten(source: String) = assertNull(jobs.resumable(source))

    @Then("the loading of {string} found {int} new works")
    fun found(source: String, works: Int) = assertEquals(works, jobs.status(source).newItems)

    /** The application started again, its last stop having left the job running: the start goes on with it. */
    @When(
        "the application starts again, its last stop having left the loading of the whole catalogue of {string} running"
    )
    fun leftRunning(source: String) {
        settings.set("job.$source.running", SourceMode.SCRAPE_ALL.name)
        jobs.resume()
    }

    @Then("the site {string} keeps the work {string}")
    fun kept(source: String, work: String) = assertNotNull(stores.source(source)!!.items.idOf(work), "$source: $work")
}
