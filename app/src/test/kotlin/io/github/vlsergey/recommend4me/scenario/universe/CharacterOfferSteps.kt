package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.Candidate
import io.github.vlsergey.recommend4me.api.model.FacetAnswer
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * What a work of a universe is offered to mark of its characters: every one it may have, by the model's chance, then by
 * how often its texts name them, "…" the likeliest and the most named, the passages naming one or a pairing; a
 * character main or secondary, never shown, given or offered in both, the user's word over the model's; the original
 * characters many persons, in both; every pair of the main characters given or offered.
 */
class CharacterOfferSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val items: ItemsController,
    private val candidates: SuggestionsController,
) {
    /** The answer the user's last word was answered with: the facets it tells the page of. */
    private var answered: FacetAnswer? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun valuesOf(work: String, source: String, facet: String) =
        items.getItem(source, idOf(source, work)).body!!.allFacets.find { it.facet == facet }?.propertyValues.orEmpty()

    /** The keys of the values the work shows of the [facet]. */
    private fun shown(work: String, source: String, facet: String) = valuesOf(work, source, facet).map { it.key }

    private fun offered(work: String, source: String, facet: String) =
        candidates.getCandidates(source, idOf(source, work), facet, null, null).body!!

    /** The keys the work shows or offers of the [facet]. */
    private fun shownOrOffered(work: String, source: String, facet: String) =
        shown(work, source, facet) + offered(work, source, facet).map { it.key }

    @Then("the characters given or offered to the work {string} of {string} are {string}, none both")
    fun givenOrOffered(work: String, source: String, characters: String) {
        val offered = offered(work, source, UniverseFacets.CHARACTERS).map { it.key }
        val given = valuesOf(work, source, UniverseFacets.CHARACTERS).filter { it.offered != true }.map { it.key }
        assertEquals(characters.split(", ").toSet(), (offered + given).toSet(), "offered $offered, given $given")
        assertTrue(offered.none { it in given }, "offered $offered, given $given")
    }

    /** The likeliest first; after them those the model has no chance of, the most named first. */
    @Then("the characters offered to the work {string} of {string} are the likeliest first, then those of no chance")
    fun likeliestFirst(work: String, source: String) {
        val chances = offered(work, source, UniverseFacets.CHARACTERS).map { it.chance }
        assertTrue(
            chances.dropWhile { it != null }.all { it == null } &&
                chances.filterNotNull().zipWithNext().all { (a, b) -> a >= b },
            "the likeliest first: $chances",
        )
    }

    /** Given or offered as the model's chance falls: when offered, named so by the work's texts. */
    @Then(
        "the character {string} offered to the work {string} of {string}, if offered, is named {int} time(s) by " +
            "its texts"
    )
    fun mentioned(character: String, work: String, source: String, times: Int) {
        offered(work, source, UniverseFacets.CHARACTERS)
            .find { it.key == character }
            ?.let {
                assertEquals(times, it.mentions)
            }
    }

    @Then("the character {string} offered to the work {string} of {string}, if offered, is named {string}")
    fun offeredNamed(character: String, work: String, source: String, name: String) =
        assertEquals(name, offered(work, source, UniverseFacets.CHARACTERS).find { it.key == character }?.name ?: name)

    /** "…": the likeliest so many, then so many more of the rest the texts name three times at least, each once. */
    @Then(
        "more characters of the work {string} of {string} are the likeliest {int}, then the {int} most named " +
            "{int} times at least"
    )
    fun more(work: String, source: String, likeliest: Int, named: Int, times: Int) {
        val offered = offered(work, source, UniverseFacets.CHARACTERS)
        val more =
            candidates.getCandidates(source, idOf(source, work), UniverseFacets.CHARACTERS, likeliest, named).body!!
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
    @Then("the passages of the work {string} of {string} naming its {string} {string} are of its annotation")
    fun passages(work: String, source: String, facet: String, key: String) {
        val quotes = candidates.getMentions(source, idOf(source, work), facet, key).body!!
        assertTrue(
            quotes.isNotEmpty() &&
                quotes.all { it.labelKey == "$source:text.annotation" && it.title == null && it.part == null },
            "quotes $quotes",
        )
    }

    /** No work has a secondary character yet: nothing learnt, every character of the universe offered all the same. */
    @Then("the {string} offered to the work {string} of {string} are some, of no chance")
    fun untaught(facet: String, work: String, source: String) {
        val offered = offered(work, source, facet)
        assertTrue(offered.isNotEmpty() && offered.all { it.chance == null }, "$facet $offered")
    }

    /** Offered with every name it goes by, the shown one first — unless the model gives it as a main one. */
    @Then(
        "the character {string} is offered to the work {string} of {string} as a secondary one by its names " +
            "{string}, unless given as a main one"
    )
    fun secondaryNames(character: String, work: String, source: String, names: String) {
        val offered = offered(work, source, UniverseFacets.SECONDARY_CHARACTERS).firstOrNull { it.key == character }
        if (offered != null) assertEquals(names.split(", "), offered.names)
        else assertTrue(character in shown(work, source, UniverseFacets.CHARACTERS), "$character given as a main one")
    }

    @Then("the work {string} of {string} has the {string} neither shown nor offered of its {string}")
    fun neither(work: String, source: String, key: String, facet: String) =
        assertTrue(key !in shownOrOffered(work, source, facet), "$facet ${shownOrOffered(work, source, facet)}")

    @Then("the work {string} of {string} has the {string} shown or offered of its {string}")
    fun either(work: String, source: String, key: String, facet: String) =
        assertTrue(key in shownOrOffered(work, source, facet), "$facet ${shownOrOffered(work, source, facet)}")

    @Then("the work {string} of {string} has the {string} shown or offered of its {string}, or shown of its {string}")
    fun eitherOrShown(work: String, source: String, key: String, facet: String, shownOf: String) =
        assertTrue(key in shownOrOffered(work, source, facet) || key in shown(work, source, shownOf))

    @Then("the work {string} of {string} shows the {string} of its {string}, not of its {string}")
    fun shownOf(work: String, source: String, key: String, facet: String, not: String) =
        assertTrue(key in shown(work, source, facet) && key !in shown(work, source, not))

    /** The user's word, the answer it was answered with kept: what it tells the page of. */
    @When("the user says the work {string} of {string} has the {string} {string}, the answer read")
    fun says(work: String, source: String, facet: String, key: String) {
        answered =
            corrections
                .correctFacet(source, idOf(source, work), FacetCorrection(facet = facet, added = true, key = key))
                .body!!
    }

    /** The answer tells the page of both facets: the other shows it no more. */
    @Then("the answer tells the fields {string}, the {string} hiding {string}")
    fun told(facets: String, facet: String, key: String) {
        val told = assertNotNull(answered).facets.associateBy { it.facet }
        assertEquals(facets.split(", ").toSet(), told.keys)
        assertTrue(key in told.getValue(facet).hidden, "$facet ${told[facet]}")
    }

    /** The earlier answer taken back, not shown crossed out. */
    @Then("the answer tells the {string} with no answer on {string}, hiding it")
    fun takenBack(facet: String, key: String) {
        val told = assertNotNull(answered).facets.single { it.facet == facet }
        assertTrue(told.answers.none { it.key == key } && key in told.hidden, "$facet $told")
    }

    /** Shown by the key of its words; its name, which the model reads, stays one language. */
    @Then("the work {string} of {string} shows its {string} {string} by the key {string}")
    fun byKey(work: String, source: String, facet: String, key: String, nameKey: String) =
        assertEquals(nameKey, valuesOf(work, source, facet).single { it.key == key }.nameKey)

    @Then("the work {string} of {string} shows its original character {string} named as the model reads it")
    fun originalNamed(work: String, source: String, key: String) =
        assertEquals(
            UniverseFacet.ORIGINAL_CHARACTERS.getValue(key),
            valuesOf(work, source, UniverseFacets.CHARACTERS).single { it.key == key }.name,
        )

    /** A pair of characters added after the fitting too: the model has no chance of it, offered all the same. */
    @Then(
        "every pair of the main characters of the work {string} of {string} and the original ones is given or " +
            "offered, {string} among them"
    )
    fun pairs(work: String, source: String, among: String) {
        val had =
            valuesOf(work, source, UniverseFacets.CHARACTERS)
                .filter { it.offered != true && it.corrected != FacetValueInfo.Corrected.REMOVED }
                .map { it.key }
        val mains = (had + UniverseFacet.ORIGINAL_CHARACTERS.keys).distinct().sorted()
        val pairs = mains.flatMapIndexed { k, a -> mains.drop(k + 1).map { b -> UniverseFacet.pairing(a, b) } }.toSet()
        assertTrue(among in pairs, "pairs $pairs")
        val pairings = shownOrOffered(work, source, UniverseFacets.PAIRINGS)
        assertTrue(pairings.containsAll(pairs), "pairings $pairings, pairs $pairs")
    }

    private companion object {
        /**
         * The most named first: a comparator of Java's factory, not Kotlin's inlined one, whose class beside the glue
         * the CI's instrumented run could not load.
         */
        val MOST_NAMED: Comparator<Candidate> = Comparator.comparingInt<Candidate> { it.mentions ?: 0 }.reversed()
    }
}
