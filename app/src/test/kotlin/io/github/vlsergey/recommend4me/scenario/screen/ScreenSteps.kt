package io.github.vlsergey.recommend4me.scenario.screen

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import kotlin.test.assertEquals
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** The addresses of the screens of the interface as a browser opens them, through the application's own handling. */
class ScreenSteps(context: WebApplicationContext) {
    private val browser: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /** What the address the browser opened last answered. */
    private var answered: MockHttpServletResponse? = null

    @When("the browser opens the address {string}")
    fun opens(address: String) {
        answered = browser.perform(get(address)).andReturn().response
    }

    @Then("the page of the interface is shown")
    fun interfaceShown() {
        val response = answered!!
        assertEquals(listOf<Any?>(200, "/index.html"), listOf(response.status, response.forwardedUrl))
    }

    @Then("there is no such page") fun none() = assertEquals(404, answered!!.status)
}
