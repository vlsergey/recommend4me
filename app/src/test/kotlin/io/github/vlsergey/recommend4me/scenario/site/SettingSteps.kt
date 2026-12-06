package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.settings.SettingsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The settings of a site's source as the user's screen shows them: a source of none not listed, a secret never sent
 * back but told set, a default shown till a value is given, a blank given the default again; an unknown key refused,
 * and a source unknown.
 */
class SettingSteps(private val api: SettingsController, private val settings: Settings) {
    private fun shown(source: String, key: String) =
        api.getSettings().body!!.single { it.source == source }.propertyValues.single { it.key == key }

    @Then("the settings of the sites list none of {string}")
    fun unlisted(source: String) = assertTrue(api.getSettings().body!!.none { it.source == source })

    @Then("the setting {string} of {string} is not set, worded by {string}")
    fun unset(key: String, source: String, words: String) {
        val shown = shown(source, key)
        assertEquals(false to words, shown.set to shown.labelKey)
    }

    @Then("the setting {string} of {string} shows {string}")
    fun shows(key: String, source: String, value: String) = assertEquals(value, shown(source, key).value)

    @Then("the setting {string} of {string} is set, shown not, kept as {string}")
    fun secret(key: String, source: String, kept: String) {
        val shown = shown(source, key)
        assertEquals(true, shown.set)
        assertNull(shown.value)
        assertEquals(kept, settings.of(source).get(key))
    }

    @Then("setting {string} of {string} is refused: no such setting")
    fun noSetting(key: String, source: String) {
        val refused = assertFailsWith<Refused> { api.updateSourceSettings(source, mapOf(key to "1")) }
        assertEquals(Refusal.NO_SETTING to mapOf("setting" to key), refused.refusal to refused.params)
    }

    @Then("setting anything of {string} is refused: no such source")
    fun noSource(source: String) =
        assertNotFound(Refusal.NO_SUCH_SOURCE) { api.updateSourceSettings(source, emptyMap()) }
}
