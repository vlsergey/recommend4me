package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.github.vlsergey.recommend4me.FakeSites
import io.github.vlsergey.recommend4me.settings.SettingsController
import kotlin.test.assertTrue
import org.springframework.http.MediaType

/**
 * A site a plugin asks itself, as a scenario says it answers ([FakeSites]), and the settings of its source as the user
 * gives them. The sites' answers forgotten after every scenario.
 */
class SiteSteps(private val sites: FakeSites, private val settings: SettingsController) {

    /** The site answers the [address] with the page its plugin keeps saved as [saved] (`<plugin>/pages/<name>`). */
    @Given("the site answers {string} with the page saved as {string}")
    fun answers(address: String, saved: String) {
        val bytes = javaClass.getResource("/$saved")?.readBytes() ?: error("No page saved as $saved")
        val type =
            if (saved.endsWith(".json")) MediaType.APPLICATION_JSON else MediaType("text", "html", Charsets.UTF_8)
        sites.answers(address, bytes, type)
    }

    @Given("the setting {string} of the site {string} is {string}")
    fun setting(key: String, source: String, value: String) =
        assertTrue(settings.updateSourceSettings(source, mapOf(key to value)).statusCode.is2xxSuccessful)

    @After fun forgotten() = sites.forget()
}
