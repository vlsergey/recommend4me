package io.github.vlsergey.recommend4me.scenario.page

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.page.PagesController
import kotlin.test.assertEquals

/**
 * What the extension shows on an author's own page of a site: the site's counts of the author's works, each told
 * against the works the source keeps of the author.
 */
class AuthorCountSteps(private val pages: PagesController) {

    /**
     * Every count the page places, in order, a row a "role", what the site said "on the site" and, if the row says, the
     * works the source "kept" — not of an author whose works the scenarios of other pages keep too.
     */
    @Then("the page {string} counts the author's works:")
    fun counts(url: String, rows: DataTable) {
        val counts = pages.getPage(url).body!!.authorCounts.orEmpty()
        val kept = rows.asMaps().all { it["kept"] != null }
        assertEquals(
            rows.asMaps().map { listOf(it["role"], it["on the site"], it["kept"]) },
            counts.map { listOf(it.role.value, "${it.seen}", if (kept) "${it.kept}" else null) },
        )
    }
}
