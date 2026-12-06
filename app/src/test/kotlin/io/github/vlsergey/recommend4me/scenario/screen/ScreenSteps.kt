package io.github.vlsergey.recommend4me.scenario.screen

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import kotlin.test.assertEquals
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** The addresses of the screens of the interface as a browser opens them, through the application's own handling. */
class ScreenSteps(context: WebApplicationContext) {
    private val browser: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /** What the browser shows of each address, a row an address: "the interface" (its one page) or "no page". */
    @Then("the browser opening the addresses shows:")
    fun shows(rows: DataTable) =
        rows.asLists().forEach { (address, shown) ->
            val response = browser.perform(get(address!!)).andReturn().response
            when (shown) {
                "the interface" ->
                    assertEquals(listOf<Any?>(200, "/index.html"), listOf(response.status, response.forwardedUrl))
                "no page" -> assertEquals(404, response.status, address)
                else -> error("no page \"$shown\" of the interface")
            }
        }
}
