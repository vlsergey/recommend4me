package io.github.vlsergey.recommend4me.scenario.part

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

    @Given("the site {string} has the work {string} of {int} chapter(s)")
    fun work(source: String, work: String, chapters: Int) {
        siteWorks.send(
            source,
            mapOf("work" to work, "title" to "The work $work", "tags" to "space", "annotation" to "A work"),
        )
        chaptered(source, work, chapters)
    }

    /** A chapter more of the work, of a date the stage's mark is past: no work's chapters are read to find it. */
    @When("the work {string} of {string} is given {int} chapters, the stage's mark past their date")
    fun markedPast(work: String, source: String, chapters: Int) {
        chaptered(source, work, chapters)
        val index = lists.of(stores.source(source)!!.type)
        WorkScope.entries.forEach {
            index.stages.changed(StageMarks.markKey(WorkStage.WINDOWS, it, source), Long.MAX_VALUE / 2)
            StageMarks.forgetSweep(index, WorkStage.WINDOWS, it)
        }
        index.commit()
    }

    /** Every turn of the works not marked or rated, a portion of two works each, till none is left. */
    @When("the stage of the chapters' windows of {string} turns, two works a portion, till none is left")
    fun turns(type: String) = inBackground {
        var cursor: TaskCursor? = TaskCursor.FIRST
        while (cursor != null) cursor = partVectors.turn(type, WorkScope.OTHER, cursor, PORTION)
    }

    @When("the stage of the chapters' windows of {string} is to be done of every work again")
    fun reset(type: String) = sweeps.reset(WorkStage.WINDOWS, type, stores.type(type)!!.sources.map { it.id })

    @Then("every chapter of the work {string} of {string} has its windows, each once: {int} chapters")
    fun windowed(work: String, source: String, chapters: Int) {
        val windows = stores.source(source)!!.parts.windows
        val id = idOf(source, work)
        assertEquals(setOf(id), windows.windowCountsOf(listOf(id), windowsId).keys, "the work's windows")
        assertEquals(0, waiting(work, source), "every part's windows")
        assertEquals(chapters, stores.source(source)!!.parts.workWindows.byPart(id, windowsId).size)
    }

    @Then("{int} chapter(s) of the work {string} of {string} wait(s) for its windows")
    fun waits(count: Int, work: String, source: String) = assertEquals(count, waiting(work, source))

    private fun waiting(work: String, source: String) =
        stores.source(source)!!.parts.windows.waitingOf(listOf(idOf(source, work)), windowsId).size

    companion object {
        /** The content type of the scenario and its site. */
        const val TYPE = "parted"
        const val SITE = "partsite"

        /** The works a turn of the stage takes. */
        private const val PORTION = 2
    }
}
