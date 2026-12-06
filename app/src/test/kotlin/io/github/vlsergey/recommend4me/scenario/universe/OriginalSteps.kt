package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.api.model.UniverseRelationRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A work its site says is an original, never marked by the user, given a universe whose characters are read — of its
 * own, or merged into the universe of a site's fandom that read none —: the models of its characters fitted of works of
 * the universe whose characters the user named and of works of none. What the user then has to choose is checked by
 * [OriginalCharacterSteps].
 */
class OriginalSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val items: ItemsController,
    private val corrections: CorrectionsController,
    private val universes: UniversesController,
    private val settings: Settings,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val suggestions: FacetSuggestions,
) {
    /** The universe the scenario speaks of as "that universe". */
    var universe: String? = null
        private set

    /** The site whose fields the scenario has learnt by a suggester of its choice. */
    private var learnt: String? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** Every field of the site learnt by the suggester [id]; the installed one of none. */
    private fun learntBy(source: String, id: String?) =
        stores.source(source)!!.schema.facets.forEach { settings.set(Plugins.suggesterSetting(source, it.key), id) }

    /** A work of the site: "<work>|<title>|<tags>|<annotation>|<pairings>". */
    private fun page(source: String, work: String, page: String) {
        check(page.startsWith("$work|")) { page }
        siteWorks.sendInOrder(source, page.split('|'))
    }

    /** A work of the site of its [fandoms] ("<key>:<name>"), its title, tags and annotation. */
    private fun ofFandoms(source: String, work: String, fields: List<String>, fandoms: String) {
        siteWorks.send(
            source,
            mapOf(
                "work" to work,
                "title" to fields[0],
                "tags" to fields[1],
                "annotation" to fields[2],
                "fandoms" to fandoms,
            ),
        )
    }

    @Given("the fields of the site {string} are learnt by {string}")
    fun learnt(source: String, suggester: String) {
        learnt = source
        learntBy(source, suggester)
    }

    /**
     * [count] works of the universe added of the entry, of words of their own, the user saying each is of it, and as
     * many of none; of half of each the user says what characters they have — the [characters] of the universe's works,
     * none of the others' —, and that there are no others. The models made of them now.
     */
    @Given(
        "the site {string} has {int} works of the universe {string} of {string} and as many of none, of half of " +
            "them the user saying the characters {string} and no other"
    )
    fun taught(source: String, count: Int, entry: String, catalogue: String, characters: String) {
        val universe = universes.addUniverse(UniverseRef(catalogue, entry)).body!!.value
        assertTrue(universes.getUniverse(universe).body!!.characters, "the universe's characters are read")
        this.universe = universe
        repeat(count) { k ->
            page(source, "p$k", "p$k|Pilots $k|space|Pilots fly starships in orbit near planets $k|")
            page(source, "q$k", "q$k|Knights $k|dragons|A knight guards the princess in the castle $k|")
            corrections.correctFacet(
                source,
                idOf(source, "p$k"),
                FacetCorrection("universe", added = true, key = universe),
            )
        }
        repeat(count / 2) { k ->
            characters.split(", ").forEach {
                corrections.correctFacet(
                    source,
                    idOf(source, "p$k"),
                    FacetCorrection("characters", added = true, key = it),
                )
            }
            corrections.completeFacet(source, idOf(source, "p$k"), "characters")
            corrections.completeFacet(source, idOf(source, "q$k"), "characters")
        }
        val store = stores.source(source)!!
        inBackground {
            indexing.writeWaiting(store.type)
            textVectors.encodeNow(store.type)
            suggestions.refresh(store)
        }
    }

    /** Of words of neither the universe's works nor the others': the universe is the user's word, not the model's. */
    @When("the site {string} gives the work {string} as an original")
    fun original(source: String, work: String) =
        ofFandoms(
            source,
            work,
            listOf("The courier", "letters", "A courier carries letters across the desert"),
            "originals:Originals",
        )

    @Then(
        "the work {string} of {string} is marked by nothing, an original by its site, not of that universe by the model"
    )
    fun unmarked(work: String, source: String) {
        val facets = items.getItem(source, idOf(source, work)).body!!.allFacets
        assertTrue(facets.all { f -> f.propertyValues.all { it.corrected == null } }, "unmarked $facets")
        val guessed = facets.single { it.facet == UniverseFacets.UNIVERSE }.propertyValues
        assertTrue(guessed.none { it.key == universe && it.likely == true }, "the model's universe $guessed")
        // The site's own value: neither the user's nor the model's
        val kind = facets.single { it.facet == UniverseFacets.KIND }.propertyValues
        assertEquals(listOf(UniverseFacets.ORIGINAL), kind.filter { it.inferred != true }.map { it.key }, "kind $kind")
    }

    @When("the user says the work {string} of {string} is of that universe")
    fun said(work: String, source: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection("universe", added = true, key = universe))
    }

    /** A work of the site's fandom, whose universe drafted of it the scenario speaks of next. */
    @When("the site {string} gives the work {string} of its fandom {string} named {string}")
    fun ofFandom(source: String, work: String, fandom: String, name: String) =
        ofFandoms(source, work, listOf("The harbour", "ships", "Boats rest in the harbour"), "$fandom:$name")

    /**
     * The universe drafted of the work's fandom, reading no characters, has that universe merged into it (2026-11-23,
     * of Harry Potter: the universe of the site's fandoms kept, the one of the entry merged): it is "that universe"
     * now.
     */
    @When("that universe is merged into the universe drafted of the fandom of the work {string} of {string}")
    fun merged(work: String, source: String) {
        val facets = items.getItem(source, idOf(source, work)).body!!.allFacets
        val drafted =
            facets.single { it.facet == UniverseFacets.UNIVERSE }.propertyValues.single { it.draftedFrom != null }
        assertFalse(universes.getUniverse(drafted.key).body!!.characters, "the site's universe reads no characters")
        universes.relateUniverses(UniverseRelationRequest(drafted.key, universe!!, UniverseRelation.MERGED))
        val listed = universes.listUniverses(null, null, null, null, null, null, 0, LISTED).body!!.universes
        assertTrue(listed.none { it.value == universe }, "merged")
        universe = drafted.key
        assertTrue(universes.getUniverse(drafted.key).body!!.characters, "the characters are read after the merge")
    }

    @After
    fun installed() {
        learnt?.let { learntBy(it, null) }
    }

    companion object {
        /** The site of the scenarios alone: its models of its own works. */
        const val SITE = "originalsite"

        /** The universes listed at once. */
        private const val LISTED = 500
    }
}
