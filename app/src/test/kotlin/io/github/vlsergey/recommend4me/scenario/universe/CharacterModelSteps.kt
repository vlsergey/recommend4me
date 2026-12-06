package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.suggestion.SuggestionTaskFile
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListModelValues
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.beans.factory.annotation.Value

/**
 * The characters and the pairings of the works of a universe worked out by the model within it: pilots of the universe
 * named by their site's line of pairings, knights of no universe, of most of them the user's word — what characters,
 * what pairing, no other —, two items of one work held out together. The characters given a work of the universe, kept
 * for the list's filters, no other guessed; a work said of no universe given none of one, its site's line shown above.
 */
class CharacterModelSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val items: ItemsController,
    private val candidates: SuggestionsController,
    private val suggestions: FacetSuggestions,
    private val indexes: ListIndexes,
    private val added: UniverseSteps,
    /** The folder every fitting of a facet keeps its task in, as a bench reads it. */
    @param:Value("\${recommend4me.suggestion.tasks-folder}") private val tasksFolder: String,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** A work of the site: "<work>|<title>|<tags>|<annotation>|<pairings>". */
    private fun page(source: String, work: String, page: String) {
        check(page.startsWith("$work|")) { page }
        siteWorks.sendInOrder(source, page.split('|'))
    }

    private fun answer(source: String, work: String, facet: String, key: String) =
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(facet = facet, added = true, key = key))

    private fun facets(work: String, source: String) = items.getItem(source, idOf(source, work)).body!!.allFacets

    private fun valuesOf(work: String, source: String, facet: String) =
        facets(work, source).find { it.facet == facet }?.propertyValues.orEmpty()

    /**
     * [count] pilots "p0"… and as many knights "q0"…, each of its line of pairings, the pilots said of the universe.
     */
    @Given(
        "the site {string} has {int} works of pilots said of the universe {string} of {string}, their line of " +
            "pairings {string}, and as many of knights, theirs {string}"
    )
    fun pilotsAndKnights(
        source: String,
        count: Int,
        universe: String,
        catalogue: String,
        pilots: String,
        knights: String,
    ) {
        repeat(count) { k ->
            page(source, "p$k", "p$k|Pilots $k|space|Pilots fly starships in orbit near planets $k|$pilots")
            page(source, "q$k", "q$k|Knights $k|dragons|A knight guards the princess in the castle $k|$knights")
        }
        repeat(count) { k -> answer(source, "p$k", UniverseFacets.UNIVERSE, added.valueOf(catalogue, universe)) }
    }

    /**
     * Of a few of them, how sure the model is of the rest hangs on how the works fell into its folds; "no other": the
     * model learns of the user's word alone, the other characters of the universe its noes, no pairing of an original
     * character a chance of nothing.
     */
    @Given(
        "of {int} pilots of {string} the user says the characters {string} and the pairing {string}, and no other " +
            "of either"
    )
    fun pilotsAnswered(count: Int, source: String, characters: String, pairing: String) =
        repeat(count) { k ->
            characters.split(", ").forEach { answer(source, "p$k", UniverseFacets.CHARACTERS, it) }
            corrections.completeFacet(source, idOf(source, "p$k"), UniverseFacets.CHARACTERS)
            answer(source, "p$k", UniverseFacets.PAIRINGS, pairing)
            corrections.completeFacet(source, idOf(source, "p$k"), UniverseFacets.PAIRINGS)
        }

    /** What the model learns of the knights' texts: no character. */
    @Given("of {int} knights of {string} the user says no universe and no character")
    fun knightsAnswered(count: Int, source: String) =
        repeat(count) { k ->
            corrections.completeFacet(source, idOf(source, "q$k"), UniverseFacets.UNIVERSE)
            corrections.completeFacet(source, idOf(source, "q$k"), UniverseFacets.CHARACTERS)
        }

    @When("the models of the fields of {string} are fitted, as after the quiet")
    fun fitted(source: String) = inBackground { suggestions.refresh(stores.source(source)!!) }

    @Then("the work {string} of {string} is given by the model the characters {string}")
    fun given(work: String, source: String, characters: String) {
        val values = valuesOf(work, source, UniverseFacets.CHARACTERS)
        assertEquals(characters.split(", ").toSet(), values.filter { it.inferred == true }.map { it.key }.toSet())
    }

    /** Kept for the filters in the index of the list: the filter of the list runs no model. */
    @Then("the list's filters keep of the work {string} of {string} the characters {string}")
    fun listed(work: String, source: String, characters: String) {
        val id = idOf(source, work)
        val kept = indexes.of(stores.typeOf(source).id).written { ListModelValues.of(it, source, listOf(id)) }[id]
        assertEquals(characters.split(", ").toSet(), kept?.get(UniverseFacets.CHARACTERS).orEmpty().toSet())
    }

    @Then("the work {string} of {string} shows the character {string} named {string}")
    fun named(work: String, source: String, character: String, name: String) =
        assertEquals(name, valuesOf(work, source, UniverseFacets.CHARACTERS).single { it.key == character }.name)

    @Then("the work {string} of {string} is given the pairing {string} alone, named {string}")
    fun pairing(work: String, source: String, pairing: String, name: String) {
        val pairings = valuesOf(work, source, UniverseFacets.PAIRINGS)
        val given = assertNotNull(pairings.singleOrNull { it.offered != true }, "the pairing given of $pairings")
        assertEquals(pairing to name, given.key to given.name)
    }

    /** No other character guessed; the others it may have offered by "…", with no chance. */
    @Then("the work {string} of {string} is offered no character beside them, more offering {string} of no chance")
    fun noOther(work: String, source: String, character: String) {
        val characters = valuesOf(work, source, UniverseFacets.CHARACTERS)
        assertEquals(0, characters.filter { it.corrected == null }.count { it.offered == true }, "$characters")
        val more = candidates.getCandidates(source, idOf(source, work), UniverseFacets.CHARACTERS, null, null).body!!
        assertTrue(more.any { it.key == character && it.chance == null }, "more $more")
    }

    /**
     * Of the task of the characters the fitting kept in the folder of the tasks: the items of one work held out
     * together (#51), and "no other" saying no of the characters a work may have alone (#46) — of its universe's and
     * the original ones, never of a character a knight said of no universe could not have whatever its texts say.
     */
    @Then(
        "the task of the characters of {string} holds {string} and {string} in one fold, each of its first {int} " +
            "pilots and knights saying no only of what it may have"
    )
    fun task(source: String, one: String, other: String, count: Int) {
        val task = SuggestionTaskFile.read(Path.of(tasksFolder, "$source-characters-0.task.gz"))
        val ids = task.itemIds.toList()
        assertEquals(
            task.foldKeys[ids.indexOf(idOf(source, one))],
            task.foldKeys[ids.indexOf(idOf(source, other))],
            "the folds of $one and $other",
        )
        (0 until count)
            .flatMap { listOf("p$it", "q$it") }
            .forEach { work ->
                val row = ids.indexOf(idOf(source, work))
                val may = assertNotNull(task.allowed[row], "what $work may have").toSet()
                val rejected = task.rejected[row].toList()
                assertTrue(rejected.all { it in may }, "$work rejects $rejected, of $may")
            }
    }

    /** A universe the model gives a work, more likely than not, lets it have the universe's characters. */
    @Then(
        "the work {string} of {string}, if the model gives it the universe {string} of {string}, has a character of " +
            "{string} to choose"
    )
    fun ofGiven(work: String, source: String, universe: String, catalogue: String, of: String) {
        val value = added.valueOf(catalogue, universe)
        if (valuesOf(work, source, UniverseFacets.UNIVERSE).none { it.key == value && it.inferred == true }) return
        val chosen =
            valuesOf(work, source, UniverseFacets.CHARACTERS).map { it.key } +
                candidates.getCandidates(source, idOf(source, work), UniverseFacets.CHARACTERS, null, null).body!!.map {
                    it.key
                }
        assertTrue(chosen.any { it.startsWith("$of:") }, "characters of $work $chosen")
    }

    /** Said to have no universe: no characters of one, only its site's line, and the original characters offered. */
    @Then(
        "the work {string} of {string} has of its characters and pairings offers alone, its site's line {string} above"
    )
    fun offersAlone(work: String, source: String, line: String) {
        val fields =
            facets(work, source).filter {
                it.facet == UniverseFacets.CHARACTERS || it.facet == UniverseFacets.PAIRINGS
            }
        assertTrue(
            fields.all { f ->
                f.propertyValues.all { it.offered == true } &&
                    f.said.orEmpty().flatMap { it.words }.map { it.name } == listOf(line)
            },
            "$fields",
        )
    }

    @Then("the work {string} of {string} has above its characters its site's line {string}")
    fun lineAbove(work: String, source: String, line: String) =
        assertEquals(
            listOf(line),
            facets(work, source)
                .single { it.facet == UniverseFacets.CHARACTERS }
                .said
                .orEmpty()
                .flatMap { it.words }
                .map { it.name },
        )
}
