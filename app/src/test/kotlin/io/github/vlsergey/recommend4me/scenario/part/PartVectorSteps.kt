package io.github.vlsergey.recommend4me.scenario.part

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.part.PartVectors
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.TaskCursor
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import io.github.vlsergey.recommend4me.worklist.StageMarks
import io.github.vlsergey.recommend4me.worklist.StageSweeps
import io.github.vlsergey.recommend4me.worklist.WorkStage
import kotlin.test.assertEquals

/**
 * The vectors of the chapters of the works, a portion of works a turn: every part of the works of a turn encoded, its
 * windows — the works of several parts, of parts more than a batch of the encoder —, each part once; the portion's
 * parts read by their works, not looked for past the last part given over the table (owner, 2026-11-24: a turn of 50
 * works of ficbook took 47 s, its every batch walking the parts of 1.4 million works to the end of the table). Of a
 * content type and a site of their own ([TYPE], [SITE]): the stage of the chapters' windows the scenario sets at nought
 * and turns by hand is of its works alone, the stages of every other scenario's works waiting for theirs as the
 * background turns it.
 */
class PartVectorSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val partVectors: PartVectors,
    private val plugins: Plugins,
    private val lists: ListIndexes,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val sweeps: StageSweeps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private val windowsId
        get() = plugins.textEncoder()!!.windowsId

    /**
     * The work's [chapters] kept as its site gives them, written past the application's events: the list's index and
     * the texts' vectors of the site's type made of them.
     */
    private fun chaptered(source: String, work: String, chapters: Int) {
        val store = stores.source(source)!!
        val id = idOf(source, work)
        store.parts.save(id, (1..chapters).map { n -> PartData("c$n", n, "Chapter $n", text(id, n), null) })
        inBackground {
            indexing.writeWaiting(store.type)
            textVectors.encodeNow(store.type)
        }
    }

    private fun text(id: Long, n: Int) =
        "The $n-th chapter of $id: a road walked for days.\nA harbour of ships, and of a lantern lit on a reef."

    /**
     * The works of the site and their chapters, a row a work: its "chapters", kept as its site gives them; "dated"
     * "past the stage's mark" of chapters of a date the stage's mark is past — no work's chapters are read to find
     * them.
     */
    @Given("the site {string} has the works of chapters:")
    fun works(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val work = row.getValue("work")!!
            val chapters = row.getValue("chapters")!!.toInt()
            if (row["dated"] == null) {
                siteWorks.send(
                    source,
                    mapOf("work" to work, "title" to "The work $work", "tags" to "space", "annotation" to "A work"),
                )
                chaptered(source, work, chapters)
            } else {
                assertEquals(PAST_MARK, row["dated"])
                markedPast(source, work, chapters)
            }
        }

    private fun markedPast(source: String, work: String, chapters: Int) {
        chaptered(source, work, chapters)
        val index = lists.of(stores.source(source)!!.type)
        WorkScope.entries.forEach {
            index.stages.changed(StageMarks.markKey(WorkStage.WINDOWS, it, source), Long.MAX_VALUE / 2)
            StageMarks.forgetSweep(index, WorkStage.WINDOWS, it)
        }
        index.commit()
    }

    /**
     * Every turn of the works not marked or rated, a portion of two works each, till none is left — from the first work
     * again, the stage to be done of every work again, if it says so.
     */
    @When(
        "^the stage of the chapters' windows of \"([^\"]*)\" turns( from the first work again)?, " +
            "two works a portion, till none is left$"
    )
    fun turns(type: String, again: String?) {
        if (again != null) sweeps.reset(WorkStage.WINDOWS, type, stores.type(type)!!.sources.map { it.id })
        inBackground {
            var cursor: TaskCursor? = TaskCursor.FIRST
            while (cursor != null) cursor = partVectors.turn(type, WorkScope.OTHER, cursor, PORTION)
        }
    }

    /**
     * The chapters' windows of the works of the site, a row a work: how many of its chapters have their windows, each
     * once — the work's windows counted of it alone —, and how many wait for theirs.
     */
    @Then("the chapters' windows of the works of {string} are:")
    fun windowed(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val work = row.getValue("work")!!
            val id = idOf(source, work)
            row["with windows"]?.let { chapters ->
                val windows = stores.source(source)!!.parts.windows
                assertEquals(setOf(id), windows.windowCountsOf(listOf(id), windowsId).keys, "the windows of $work")
                assertEquals(chapters.toInt(), stores.source(source)!!.parts.workWindows.byPart(id, windowsId).size)
            }
            assertEquals(row.getValue("waiting")!!.toInt(), waiting(work, source), "the chapters of $work waiting")
        }

    private fun waiting(work: String, source: String) =
        stores.source(source)!!.parts.windows.waitingOf(listOf(idOf(source, work)), windowsId).size

    companion object {
        /** The content type of the scenario and its site. */
        const val TYPE = "parted"
        const val SITE = "partsite"

        /** The chapters of a date the stage's mark is past. */
        private const val PAST_MARK = "past the stage's mark"

        /** The works a turn of the stage takes. */
        private const val PORTION = 2
    }
}
