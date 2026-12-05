package io.github.vlsergey.recommend4me.scenario.refusal

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import kotlin.test.assertEquals
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.json.JsonMapper

/** The application asked over HTTP, as the interface asks it, through its own handling of errors (#65). */
class RefusalSteps(context: WebApplicationContext) {
    private val browser: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /** What the application answered last. */
    private var answered: MockHttpServletResponse? = null

    @When("the application is asked {string}")
    fun asked(address: String) {
        answered = browser.perform(get(address)).andReturn().response
    }

    @When("the application is sent {string} to {string}")
    fun sent(body: String, address: String) {
        answered =
            browser.perform(post(address).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().response
    }

    @Then("it answers {int} with the words {string}")
    fun answersWith(status: Int, code: String) {
        val response = answered!!
        val problem = JSON.readTree(response.contentAsString)
        assertEquals(
            listOf<Any?>(status, MediaType.APPLICATION_PROBLEM_JSON_VALUE, code),
            listOf(response.status, response.contentType, problem.get("code")?.asString()),
            response.contentAsString,
        )
    }

    @Then("it answers {int} with nothing")
    fun answersNothing(status: Int) {
        val response = answered!!
        assertEquals(listOf<Any?>(status, ""), listOf(response.status, response.contentAsString))
    }

    private companion object {
        val JSON: JsonMapper = JsonMapper.builder().build()
    }
}
