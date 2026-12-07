package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.Candidate
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHAT "…" OF A FIELD OF A WORK OFFERS — the candidates of the field beyond its line: each with its chance, its names,
 * how often the work's texts name it, its page in the catalogue; the likeliest and the most named; the passages of the
 * work's own words naming a value; the characters of a work's universe to choose on its screen and on the site's page
 * alike.
 */
class CandidateSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val pages: PagesController,
    private val candidates: SuggestionsController,
    private val universes: UniversesController,
    private val entries: UniverseEntriesController,
    private val refs: UniverseSteps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun offered(work: String, source: String, facet: String, likeliest: Int? = null, named: Int? = null) =
        candidates.getCandidates(source, idOf(source, work), facet, likeliest, named).body!!

    /**
     * The candidates "…" offers, a row a "value" by its key and whether "offered": "yes", "no", or "if at all" — as the
     * model's chance falls — and of one offered its "name", its "names", how many "times named" by the work's texts,
     * its "chance" ("none" or "some"), its "page"; the columns of the table alone, an empty cell unchecked.
     */
    @Then("the work {string} of {string} offers more of its {word}:")
    fun offersMore(work: String, source: String, facet: String, rows: DataTable) {
        val more = offered(work, source, facet)
        rows.asMaps().forEach { row ->
            val value = row.getValue("value")!!
            val one = more.find { it.key == value }
            when (row["offered"]) {
                "no" -> assertEquals(null, one, "$value among $more")
                "yes" -> candidate(row, one ?: throw AssertionError("$value among $more"))
                else -> one?.let { candidate(row, it) }
            }
        }
    }

    private fun candidate(row: Map<String?, String?>, one: Candidate) =
        row.filterValues { !it.isNullOrEmpty() }
            .forEach { (column, value) ->
                val shown =
                    when (column) {
                        "value",
                        "offered" -> value
                        "name" -> one.name
                        "names" -> one.names.orEmpty().joinToString(", ")
                        "times named" -> "${one.mentions}"
                        "chance" -> if (one.chance == null) "none" else "some"
                        "page" -> one.url
                        else -> error("no column \"$column\" of a candidate")
                    }
                assertEquals(value, shown, "$column of $one")
            }

    /** "…": the likeliest so many, then so many more of the rest the texts name three times at least, each once. */
    @Then(
        "\"…\" of the {word} of the work {string} of {string} offers the likeliest {int}, then the {int} most named " +
            "{int} times at least"
    )
    fun likeliestAndNamed(facet: String, work: String, source: String, likeliest: Int, named: Int, times: Int) {
        val offered = offered(work, source, facet)
        val more = offered(work, source, facet, likeliest, named)
        val byText =
            offered
                .drop(likeliest)
                .filter { (it.mentions ?: 0) >= times }
                .sortedWith(MOST_NAMED)
                .take(named)
                .map { it.key }
        assertEquals(offered.take(likeliest).map { it.key } + byText, more.map { it.key }, "more $more of $offered")
        assertEquals(List(likeliest) { false } + byText.map { true }, more.map { it.named == true }, "more $more")
    }

    /** The passages naming the value, each by where it is: the annotation by the key of its label. */
    @Then("the passages of the work {string} of {string} naming its {word} {string} are of its annotation")
    fun passages(work: String, source: String, facet: String, key: String) {
        val quotes = candidates.getMentions(source, idOf(source, work), facet, key).body!!
        assertTrue(
            quotes.isNotEmpty() &&
                quotes.all { it.labelKey == "$source:text.annotation" && it.title == null && it.part == null },
            "quotes $quotes",
        )
    }

    /**
     * On the work's screen and on the site's page the universe the user gave it, a field of its characters; the model's
     * chance of every character of the universe by the rest of the work; every one of them found by its name in the
     * field of the characters — of the screen, among the characters of the universe's entries; of the page, among the
     * candidates of the work.
     */
    @Then(
        "the work {string} of {string} has to choose of the universe {string} the characters {string}, here and there"
    )
    fun toChoose(work: String, source: String, ref: String, names: String) {
        val characters = names.split(", ").toSet()
        val universe = refs.valueOf(ref)
        val screen = items.getItem(source, idOf(source, work)).body!!.allFacets
        val page = pages.getPage("https://$source.example/work/$work").body!!.item!!.facets
        listOf("the screen" to screen, "the page" to page).forEach { (where, facets) ->
            val given = facets.single { it.facet == UniverseFacets.UNIVERSE }.propertyValues
            // The user's word: added, or confirmed of the model's that gave it already
            assertTrue(given.any { it.key == universe && it.corrected in USERS }, "$where: the universe $given")
            assertTrue(facets.any { it.facet == UniverseFacets.CHARACTERS }, "$where: no field of characters")
        }
        val hints = offered(work, source, UniverseFacets.CHARACTERS)
        val chanced =
            characterValues(screen).filter { it.chance != null }.map { it.key } +
                hints.filter { it.chance != null }.map { it.key }
        assertEquals(characters, chanced.toSet().intersect(characters), "the chances of $chanced")
        foundOnTheScreen(characters, universe)
        val given = characterValues(page).filter { it.offered != true }.map { it.key }
        assertEquals(characters, (hints.map { it.key } + given).toSet().intersect(characters), "hints $hints")
        hints
            .find { it.key == PILOT }
            ?.let { pilot ->
                assertTrue((listOf(pilot.name) + pilot.names.orEmpty()).any { "pilot" in it.lowercase() }, "$pilot")
            }
    }

    private fun characterValues(facets: List<ItemFacet>) =
        facets.single { it.facet == UniverseFacets.CHARACTERS }.propertyValues

    /** Of the screen's field of the characters: the characters kept of every entry of the universe whose are read. */
    private fun foundOnTheScreen(characters: Set<String>, universe: String) {
        val linked =
            universes.listUniverses(null, null, null, null, null, null, 0, LISTED).body!!.universes.single {
                it.value == universe
            }
        assertTrue(linked.characters, "the universe's characters are read")
        val found =
            linked.propertyEntries
                .flatMap { e -> entries.listCharacters(e.catalogue, e.entry).body!! }
                .filter { it.included }
        assertTrue(found.map { it.value }.containsAll(characters), "the screen's search among $found")
        assertTrue(found.any { c -> c.value == PILOT && c.names.any { "pilot" in it.lowercase() } })
    }

    private companion object {
        /** The user's word that a work has a value. */
        val USERS = setOf(FacetValueInfo.Corrected.ADDED, FacetValueInfo.Corrected.CONFIRMED)

        /** The character of the catalogue named a pilot. */
        const val PILOT = "fake:C1"

        const val LISTED = 500

        /**
         * The most named first: a comparator of Java's factory, not Kotlin's inlined one, whose class beside the glue
         * the CI's instrumented run could not load.
         */
        val MOST_NAMED: Comparator<Candidate> = Comparator.comparingInt<Candidate> { it.mentions ?: 0 }.reversed()
    }
}
