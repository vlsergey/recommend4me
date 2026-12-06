package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import kotlin.test.assertEquals

/** A page the extension sends of the site it was read on: a page of a site the application has becomes its work. */
class CaptureSteps(private val captures: CaptureController) {
    /** The page of the work as the site gives it ([page]), read as a work of the site. */
    @Given("the extension sends the page of the work {string} of {string}: {string}")
    fun sent(work: String, source: String, page: String) =
        assertEquals(
            source,
            captures.capturePage(CaptureRequest("https://$source.example/work/$work", page)).body!!.source,
        )

    /** A page of the site other than a work's — a series', a list's — as the site gives it ([page]). */
    @When("the extension sends the page {string}: {string}")
    fun sentPage(url: String, page: String) {
        captures.capturePage(CaptureRequest(url, page))
    }

    @Then("the extension sending a page of {string} gives no work")
    fun none(url: String) = assertEquals(emptyList(), captures.capturePage(CaptureRequest(url, "x")).body!!.items)
}
