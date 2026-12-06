package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import kotlin.test.assertEquals

/** A page the extension sends of the site it was read on: a page of a site the application has becomes its work. */
class CaptureSteps(private val captures: CaptureController) {
    /** A page of the site other than a work's — a series', a list's — as the site gives it ([page]). */
    @When("the extension sends the page {string}: {string}")
    fun sentPage(url: String, page: String) {
        captures.capturePage(CaptureRequest(url, page))
    }

    @Then("the extension sending a page of {string} gives no work")
    fun none(url: String) = assertEquals(emptyList(), captures.capturePage(CaptureRequest(url, "x")).body!!.items)
}
