package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import kotlin.test.assertEquals

/** What the extension sends: a page of a site as the user opens it, as a site's plugin keeps it saved. */
class PageSteps(private val captures: CaptureController) {

    @Then("recent captures show {string} as {word} for {string}")
    fun recent(url: String, status: String, title: String) {
        val page = captures.recentCaptures().body!!.single { it.url == url }
        assertEquals(title, page.title)
        assertEquals(status, if (page.read) "read" else "unread")
    }

    /** The page at [url] sent, its content the page [saved] by its plugin (`<plugin>/pages/<name>`, test fixtures). */
    @When("the extension sends the page {string} saved as {string}")
    fun sends(url: String, saved: String) {
        val html = javaClass.getResource("/$saved")?.readText() ?: error("No page saved as $saved")
        assertEquals(200, captures.capturePage(CaptureRequest(url, html)).statusCode.value())
    }
}
