package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The centre of the windows of a type, learnt anew when a search reads twice the windows it was learnt with: a type
 * begun of a few works, or a site added of another language, is to have its windows told apart by a centre of its own —
 * as the queue's page shows its work of learning it.
 */
class CentreSteps(
    private val items: ItemsController,
    private val tasks: TasksController,
    private val pieces: PieceSteps,
    private val background: HeldBackground,
) {
    /**
     * The centre of the windows of the [type] as the searches read them, a row a thing that befalls it — a search by
     * meaning of the [line] reading the windows the type has; the site of the type given as many works again twice over
     * and a search reading them; the background run — and what the centre then is: one that "stays", one "is to be
     * learnt anew", one "is learnt anew" since the first row.
     */
    @Then("the centre of the windows of {string} goes, searched by {string}:")
    fun goes(type: String, line: String, rows: DataTable) {
        val since = OffsetDateTime.now()
        rows.asMaps().forEach { row ->
            when (val befalls = row.getValue("as")!!) {
                "a search by meaning reads the windows it was learnt with" -> searched(type, line)
                "the site has its works again twice over, and a search by meaning reads them" -> {
                    pieces.voyages(PieceSteps.SITE, MORE, "spcmore", CHAPTERS, line)
                    searched(type, line)
                }
                "the background has run" -> background.run()
                else -> error("Nothing befalls a centre as \"$befalls\"")
            }
            val work = tasks.getTask(TaskKind.FIT_FULL_TEXT_CENTRE, type, null, null, null).body
            val planned = work?.state == QueuedTask.State.PLANNED || work?.state == QueuedTask.State.WAITING
            when (val centre = row.getValue("the centre")!!) {
                "stays" -> assertEquals(false, planned, "$centre: $work")
                "is to be learnt anew" -> assertEquals(true, planned, "$centre: $work")
                else -> {
                    assertEquals("is learnt anew", centre)
                    assertEquals(QueuedTask.State.FINISHED, work?.state, "$work")
                    val ended = assertNotNull(work?.ended, "the end of $work")
                    assertTrue(ended.isAfter(since) && work.failed != true, "$work")
                }
            }
        }
    }

    private fun searched(type: String, line: String) {
        items.page(type, ItemQuery(search = line))
    }

    private companion object {
        /** The works given again twice over, of as many chapters as the scenario's: the windows thrice. */
        const val MORE = 10
        const val CHAPTERS = 12
    }
}
