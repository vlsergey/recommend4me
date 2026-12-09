package io.github.vlsergey.recommend4me.scenario.plugin

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.plugin.PluginsController
import kotlin.test.assertEquals

/** The plugins of features of their own, as the web interface reads them to show their tabs. */
class PluginSteps(private val plugins: PluginsController) {
    /** The plugins listed, a row one: its "plugin" id, its "tabs" of the screen of a work ("<key>: <label>", ", "). */
    @Then("the application lists the plugins:")
    fun listed(rows: DataTable) {
        val shown =
            plugins.listPlugins().body!!.map { p ->
                listOf(p.id, p.workTabs.joinToString(", ") { "${it.key}: ${it.label}" })
            }
        assertEquals(rows.asLists().drop(1), shown)
    }
}
