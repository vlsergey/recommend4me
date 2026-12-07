package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.page.PagesController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The values the model suggests of a work, as the extension shows them on the site's page of it — of the fields its
 * site is silent of, its kind among them, learnt of the works the user answered on of a site of their own ([SITE]).
 */
class LayerSteps(private val pages: PagesController) {
    /** Every value of the rows suggested on the site's page of the work: of its field, by its key, named so. */
    @Then("the page of the work {string} of {string} suggests:")
    fun suggests(work: String, source: String, rows: DataTable) {
        val page = pages.getPage("https://$source.example/work/$work").body!!.item!!
        rows.asMaps().forEach { row ->
            val suggested = page.suggestions.singleOrNull { it.facet == row["field"] }?.suggested.orEmpty()
            val value = assertNotNull(suggested.singleOrNull { it.key == row["value"] }, "$row among $suggested")
            assertEquals(row["name"], value.name, "$row")
        }
    }

    companion object {
        /** The site of these scenarios alone: its models of its own works. */
        const val SITE = "layersite"
    }
}
