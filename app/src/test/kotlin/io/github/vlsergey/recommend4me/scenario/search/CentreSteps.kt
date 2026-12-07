package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The centre of the windows of a type, learnt anew when a search reads twice the windows it was learnt with: a type
 * begun of a few works, or a site added of another language, is to have its windows told apart by a centre of its own.
 */
class CentreSteps(
    private val stores: Stores,
    private val centres: FullTextCentres,
    private val tasks: Tasks,
    private val background: HeldBackground,
) {
    /**
     * The centre of the windows of the [type] as the searches read them, a row a thing that befalls it — a search
     * reading twice the windows it was learnt with, or one fewer; the background run — and what the centre then is: one
     * that "stays", one "to be learnt anew", one "learnt anew" since the first row.
     */
    @Then("the centre of the windows of {string} goes:")
    fun goes(type: String, rows: DataTable) {
        val store = stores.type(type)!!
        val noted = centres.of(store)!!
        rows.asMaps().forEach { row ->
            when (val befalls = row.getValue("as")!!) {
                "a search reads twice the windows it was learnt with, but one" ->
                    centres.read(store, 2 * noted.corpus - 1)
                "a search reads twice the windows it was learnt with" -> centres.read(store, 2 * noted.corpus)
                "the background has run" -> background.run()
                else -> error("Nothing befalls a centre as \"$befalls\"")
            }
            val planned = tasks.planned.any { it.work == Task(WholeKind.FIT_FULL_TEXT_CENTRE, type = type) }
            when (val centre = row.getValue("the centre")!!) {
                "stays" -> assertEquals(false, planned, centre)
                "is to be learnt anew" -> assertEquals(true, planned, centre)
                else -> {
                    assertEquals("is learnt anew", centre)
                    assertNotEquals(noted.key, centres.of(store)!!.key)
                }
            }
        }
    }
}
