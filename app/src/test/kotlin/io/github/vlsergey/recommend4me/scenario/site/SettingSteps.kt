package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.settings.SettingsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

    /**
     * The settings of the site as its screen shows them, a row a "setting" and what it "shows": its value, "not set",
     * or "set" of a secret never shown; the key of its words it is "told by", and the value it is "kept as".
     */
    @Then("the settings of {string} show:")
    fun shows(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val key = row.getValue("setting")!!
            val shown = shown(source, key)
            when (val value = row.getValue("shows")) {
                "not set" -> assertEquals(false, shown.set, key)
                "set" -> assertEquals(true to null, shown.set to shown.value, key)
                else -> assertEquals(value, shown.value, key)
            }
            row["told by"]?.let { assertEquals(it, shown.labelKey, key) }
            row["kept as"]?.let { assertEquals(it, settings.of(source).get(key), key) }
        }

    /** Setting a key refused: "no such setting" of the source, "no such source" of any key of a source unknown. */
    @Then("setting {string} of {string} is refused: {}")
    fun refused(key: String, source: String, why: String) {
        when (why) {
            "no such setting" -> {
                val refused = assertFailsWith<Refused> { api.updateSourceSettings(source, mapOf(key to "1")) }
                assertEquals(Refusal.NO_SETTING to mapOf("setting" to key), refused.refusal to refused.params)
            }
            "no such source" ->
                assertNotFound(Refusal.NO_SUCH_SOURCE) { api.updateSourceSettings(source, mapOf(key to "1")) }
            else -> error("no refusal \"$why\" of a setting")
        }
    }
}
