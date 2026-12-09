package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.CaptureResult
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.source.PartData
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The works of a site as its pages give them: a row of a table a work, its columns the fields its page states
 * ([SitePage]) — "work" its key on the site, a title "A tale of <work>" and an annotation "A tale of <title>" unless
 * the row says otherwise —, and their chapters as the site's page of them gives them ([ChaptersPage]).
 */
class SiteWorkSteps(
    private val captures: CaptureController,
    private val background: HeldBackground,
) {
    /** What the application answered of the pages sent last: the pages it asks of the site after them. */
    var answered: List<CaptureResult> = emptyList()
        private set

    /** The works of the [rows] the site has, each read and everything that follows done. */
    @Given("the site {string} has the works:")
    fun has(source: String, rows: DataTable) {
        sends(source, rows)
        background.run()
    }

    /**
     * [count] works of every row of the [rows], "#" in a cell the work's number from 1: the site's many works alike,
     * read and everything that follows done.
     */
    @Given("the site {string} has {int} works of each of:")
    fun hasMany(source: String, count: Int, rows: DataTable) {
        answered =
            (1..count).flatMap { k ->
                rows.asMaps().map { row -> send(source, cells(row).mapValues { (_, v) -> v.replace("#", "$k") }) }
            }
        background.run()
    }

    /** The pages of the works of the [rows] as the user opens them on the site: read, nothing after it done yet. */
    @When("the extension sends the works of {string}:")
    fun sends(source: String, rows: DataTable) {
        answered = rows.asMaps().map { row -> send(source, cells(row)) }
    }

    /**
     * The chapters of the work, a blank line between two, as the site's page of them gives them: read and everything
     * that follows done.
     */
    @Given("the work {string} of {string} has the chapters:")
    fun chapters(work: String, source: String, text: String) {
        sendChapters(source, work, text.split("\n\n").mapIndexed { k, t -> PartData("p$k", k, "Chapter $k", t) })
        background.run()
    }

    /**
     * The same, the [mark] standing for a soft hyphen of the site's text: a character nobody sees, written so it is
     * seen in the scenario.
     */
    @Given("the work {string} of {string} has the chapters, {string} standing for a soft hyphen:")
    fun hyphenatedChapters(work: String, source: String, mark: String, text: String) =
        chapters(work, source, text.replace(mark, "­"))

    /**
     * The page of the chapters [parts] of the work [work] of the site [source], sent as the extension sends it: read,
     * nothing after it done yet.
     */
    fun sendChapters(source: String, work: String, parts: List<PartData>) {
        val page = CaptureRequest(ChaptersPage.url(source, work), ChaptersPage.html(parts))
        val answer = captures.capturePage(page).body!!
        assertEquals(source, answer.source, "the chapters of $work read by $source")
        assertTrue(answer.items.isNotEmpty(), "the chapters of $work read by $source")
    }

    /** The cells of a [row] by their columns, an empty one empty. */
    private fun cells(row: Map<String?, String?>): Map<String, String> =
        row.entries.associate { (k, v) -> (k ?: error("a column of no name")) to v.orEmpty() }

    /**
     * The page of the work of the [fields] in the order of the columns "work", "title", "tags", "annotation" and
     * "pairings": of a scenario's many works made one after another.
     */
    fun sendInOrder(source: String, line: List<String>): CaptureResult {
        val fields = line.dropLastWhile { it.isEmpty() }
        require(fields.size <= IN_ORDER.size) { "more fields than $IN_ORDER: $fields" }
        return send(source, IN_ORDER.zip(fields).toMap())
    }

    /** The page of the work of the [row]'s fields, sent as the extension sends it; what the application answered. */
    fun send(source: String, row: Map<String, String>): CaptureResult {
        val work = row["work"] ?: error("a work of no key: $row")
        val title = row["title"] ?: "A tale of $work"
        val fields = linkedMapOf("title" to title, "annotation" to (row["annotation"] ?: "A tale of $title"))
        row.filterKeys { it != "work" && it !in fields }.forEach { (k, v) -> fields[k] = v }
        val answer = captures.capturePage(CaptureRequest("https://$source.example/work/$work", SitePage(fields).html()))
        assertEquals(source, answer.body!!.source, "the page of $work read by $source")
        return answer.body!!
    }

    private companion object {
        val IN_ORDER = listOf("work", "title", "tags", "annotation", "pairings")
    }
}
