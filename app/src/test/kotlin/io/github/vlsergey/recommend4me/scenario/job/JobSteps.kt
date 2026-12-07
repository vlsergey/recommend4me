package io.github.vlsergey.recommend4me.scenario.job

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.JobRequest
import io.github.vlsergey.recommend4me.api.model.JobState
import io.github.vlsergey.recommend4me.api.model.SourceMode
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.job.JobsController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.scenario.application.ApplicationSteps
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A site's catalogue loaded by its job, as the user starts it on the screen of the jobs, and how far it got: one job of
 * a source at a time, none of a source of no jobs; a job of the whole catalogue remembered running till its end — a
 * start goes on with it — unless the user stopped it; a job of the updates not remembered.
 */
class JobSteps(
    private val stores: Stores,
    private val api: JobsController,
    private val settings: Settings,
    private val application: ApplicationSteps,
    private val background: HeldBackground,
) {
    private fun status(source: String) = api.listJobs().body!!.single { it.source == source }

    /** The mode of the job of [what]: "the whole catalogue" or "the updates". */
    private fun modeOf(what: String) =
        when (what) {
            "whole catalogue" -> SourceMode.SCRAPE_ALL
            "updates" -> SourceMode.UPDATES
            else -> error("no loading of \"$what\"")
        }

    /** Started and run to its end in the background. */
    @When("the user loads the {} of {string}")
    fun loads(what: String, source: String) {
        startsLoading(what, source)
        background.run()
    }

    /** Started, not run: a job runs in the background, here when the scenario runs it. */
    @When("the user starts loading the {} of {string}")
    fun startsLoading(what: String, source: String) =
        assertEquals(202, api.startJob(source, JobRequest(modeOf(what))).statusCode.value())

    @When("the user cancels the loading of {string}")
    fun cancels(source: String) = assertEquals(JobState.CANCELLING, api.cancelJob(source).body!!.state)

    /** Refused: of a source running a job already, a conflict; of a source of no jobs, no such source. */
    @Then("the user cannot start loading the updates of {string}")
    fun refused(source: String) {
        val answer = runCatching { api.startJob(source, JobRequest(SourceMode.UPDATES)) }
        answer.exceptionOrNull()?.let { assertTrue(it is Refused, "$it") }
        answer.getOrNull()?.let { assertEquals(409, it.statusCode.value()) }
    }

    /**
     * The job as the screen of the jobs shows it, a row a fact: its "state" (running, being cancelled, cancelled, done,
     * failed), its "new works", its "errors", a "failure" among whose words it tells the one given, the "message" of
     * the key the source declares, its "catalogue" "whole", whether it "goes on after a start".
     */
    @Then("the loading of {string} shows:")
    fun shows(source: String, rows: DataTable) {
        val job = status(source)
        rows.asLists().forEach { (fact, value) ->
            val said = value.orEmpty()
            when (fact) {
                "state" -> assertEquals(stateOf(said), job.state, job.failure)
                "new works" -> assertEquals(said.toInt(), job.newItems)
                "errors" -> assertEquals(said.toInt(), job.errors)
                "failure" -> assertTrue(job.failure?.contains(said) == true, "${job.failure}")
                "message" -> assertTrue(job.messageKey?.endsWith(said) == true, "${job.messageKey}")
                "catalogue" -> assertEquals(said == "whole", job.catalogue?.complete == true, "${job.catalogue}")
                "goes on after a start" ->
                    assertEquals(if (said == "yes") SourceMode.SCRAPE_ALL else null, job.resumable)
                else -> error("no fact \"$fact\" of a loading")
            }
        }
    }

    private fun stateOf(said: String) =
        if (said == "being cancelled") JobState.CANCELLING else JobState.valueOf(said.uppercase())

    /**
     * The application started again, its last stop — an outer cause, the process ended in the middle of the job —
     * having left the job running, as the stop leaves it: the start goes on with it, running till the user stops it.
     */
    @When(
        "the application starts again, its last stop having left the loading of the whole catalogue of {string} running"
    )
    fun leftRunning(source: String) {
        settings.set("job.$source.running", SourceMode.SCRAPE_ALL.name)
        application.ready()
    }

    @Then("the site {string} keeps the work {string}")
    fun kept(source: String, work: String) = assertNotNull(stores.source(source)!!.items.idOf(work), "$source: $work")
}
