package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.settings.SettingsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.http.MediaType

/**
 * A site a plugin asks itself, as a scenario says it answers ([FakeSites]), and the settings of its source as the user
 * gives them. After every scenario the sites' answers are forgotten and the settings it gave taken back.
 */
class SiteSteps(private val sites: FakeSites, private val settings: SettingsController) {
    /** The settings the scenario gave, of each source its keys. */
    private val given = mutableMapOf<String, MutableSet<String>>()

    /** The site answers the [address] with the page its plugin keeps saved as [saved] (`<plugin>/pages/<name>`). */
    @Given("the site answers {string} with the page saved as {string}")
    fun answers(address: String, saved: String) {
        val bytes = javaClass.getResource("/$saved")?.readBytes() ?: error("No page saved as $saved")
        val type =
            if (saved.endsWith(".json")) MediaType.APPLICATION_JSON else MediaType("text", "html", Charsets.UTF_8)
        sites.answers(address, bytes, type)
    }

    @Given("the site answers {string} with the HTTP response saved as {string}")
    fun recorded(address: String, saved: String) {
        val response = javaClass.getResource("/$saved")?.readText() ?: error("No response saved as $saved")
        sites.recorded(address, response.replace("\r\n", "\n"))
    }

    /**
     * The site answers a query sent to the [address] in a request's body — of a query service, every query to one
     * address — holding [holding] with the answer its plugin keeps saved as [saved].
     */
    @Given("the site answers the query to {string} holding {string} with the answer saved as {string}")
    fun answersQuery(address: String, holding: String, saved: String) {
        val bytes = javaClass.getResource("/$saved")?.readBytes() ?: error("No answer saved as $saved")
        sites.answersQuery(address, holding, bytes, MediaType.APPLICATION_JSON)
    }

    /** The site has no page at the [address] (404): what it answers of every address no scenario gave it. */
    @Given("the site answers nothing at {string}") fun nothingAt(address: String) = sites.forget(address)

    /** The site down for the first request of the [address]: the connection refused, then answered as it answers. */
    @Given("the site does not answer the first request of {string}")
    fun silentOnce(address: String) = sites.silentAt(address, 1)

    /** How many times the scenario's requests asked the site for the [address]. */
    @Given("the site is busy at the first request of {string}") fun busyOnce(address: String) = sites.busyAt(address, 1)

    @Then("the site was asked for {string} {int} times")
    fun askedTimes(address: String, times: Int) = assertEquals(times, sites.asked.count { it == address })

    /** A request of the [address] sent on by the site to the address [to]. */
    @Given("the site sends {string} on to {string}")
    fun sendsOn(address: String, to: String) = sites.redirects(address, to)

    @Given("the setting {string} of the site {string} is {string}")
    fun setting(key: String, source: String, value: String) {
        assertTrue(settings.updateSourceSettings(source, mapOf(key to value)).statusCode.is2xxSuccessful)
        given.getOrPut(source) { mutableSetOf() } += key
    }

    @After
    fun forgotten() {
        sites.forget()
        // A setting emptied is the source's default again
        given.forEach { (source, keys) -> settings.updateSourceSettings(source, keys.associateWith { "" }) }
        given.clear()
    }
}
