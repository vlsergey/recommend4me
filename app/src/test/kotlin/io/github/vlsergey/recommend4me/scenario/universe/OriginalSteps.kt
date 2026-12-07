package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.suggestion.SuggestionTaskFile
import io.github.vlsergey.recommend4me.task.inBackground
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.beans.factory.annotation.Value

/**
 * THE MODELS OF THE FIELDS OF A SITE OF ITS OWN — of the scenarios of the universes and their originals ([SITE]): every
 * field learnt by a suggester the scenario chooses, the installed one again after it; fitted as after the quiet; what
 * the fitting of the characters learnt of, as the task it keeps in the folder of the tasks tells it.
 */
class OriginalSteps(
    private val stores: Stores,
    private val settings: Settings,
    private val suggestions: FacetSuggestions,
    /** The folder every fitting of a facet keeps its task in, as a bench reads it. */
    @param:Value("\${recommend4me.suggestion.tasks-folder}") private val tasksFolder: String,
) {
    /** The site whose fields the scenario has learnt by a suggester of its choice. */
    private var learnt: String? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** Every field of the site learnt by the suggester [id]; the installed one of none. */
    private fun learntBy(source: String, id: String?) =
        stores.source(source)!!.schema.facets.forEach { settings.set(Plugins.suggesterSetting(source, it.key), id) }

    @Given("the fields of the site {string} are learnt by {string}")
    fun learnt(source: String, suggester: String) {
        learnt = source
        learntBy(source, suggester)
    }

    @When("the models of the fields of {string} are fitted, as after the quiet")
    fun fitted(source: String) = inBackground { suggestions.refresh(stores.source(source)!!) }

    /**
     * What the fitting of the characters learnt of, as the task it keeps in the folder of the tasks tells it: the items
     * of one work held out together (#51), and "no other" saying no of the characters a work may have alone (#46) — of
     * its universe's and the original ones, never of a character a work said of no universe could not have, whatever
     * its texts say — of the works "p1"… and "q1"… so many.
     */
    @Then(
        "the characters of {string} are learnt of {string} and {string} held out together, of the first {int} " +
            "pilots and knights no said only of what each may have"
    )
    fun heldOut(source: String, one: String, other: String, count: Int) {
        val task = SuggestionTaskFile.read(Path.of(tasksFolder, "$source-characters-0.task.gz"))
        val ids = task.itemIds.toList()
        assertEquals(
            task.foldKeys[ids.indexOf(idOf(source, one))],
            task.foldKeys[ids.indexOf(idOf(source, other))],
            "the folds of $one and $other",
        )
        (1..count)
            .flatMap { listOf("p$it", "q$it") }
            .forEach { work ->
                val row = ids.indexOf(idOf(source, work))
                val may = assertNotNull(task.allowed[row], "what $work may have").toSet()
                val rejected = task.rejected[row].toList()
                assertTrue(rejected.all { it in may }, "$work rejects $rejected, of $may")
            }
    }

    @After
    fun installed() {
        learnt?.let { learntBy(it, null) }
    }

    companion object {
        /** The site of the scenarios of the originals alone: its models of its own works. */
        const val SITE = "originalsite"
    }
}
