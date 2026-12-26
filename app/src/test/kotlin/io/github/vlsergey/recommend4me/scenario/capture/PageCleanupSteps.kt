package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.task.TasksController
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The saved pages visible to the browser and the count shown on the graph after a cleanup. */
class PageCleanupSteps(
    private val captures: CaptureController,
    private val tasks: TasksController,
    private val contexts: SourceContexts,
) {
    @Given("a plugin of {string} without keys kept {string} saved as {string}")
    fun legacy(site: String, url: String, saved: String) {
        val html = javaClass.getResource("/$saved")?.readText() ?: error("No page saved as $saved")
        contexts.of(site).keepPage(url, html, null)
    }

    @Then("recent captures include {string}")
    fun includes(url: String) = assertTrue(captures.recentCaptures().body!!.any { it.url == url && it.read }, url)

    @Then("recent captures omit {string}")
    fun omits(url: String) = assertFalse(captures.recentCaptures().body!!.any { it.url == url }, url)

    @Then("recent captures await a retry of {string}")
    fun awaiting(url: String) = assertTrue(captures.recentCaptures().body!!.any { it.url == url && !it.read }, url)

    @Then("cleanup of {string} reports removed pages")
    fun removed(site: String) {
        val row = tasks.listTasks().body!!.rows.single { it.what == TaskKind.CLEAN_CAPTURED_PAGES && it.source == site }
        assertTrue(row.last!!.results.single { it.key == TaskResultKey.PAGES_REMOVED }.value > 0)
    }
}
