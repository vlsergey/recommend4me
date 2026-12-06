package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.DuplicatePage
import io.github.vlsergey.recommend4me.api.model.DuplicatePair
import io.github.vlsergey.recommend4me.api.model.DuplicateSort
import io.github.vlsergey.recommend4me.api.model.DuplicateVerdict
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.PairMeasure
import io.github.vlsergey.recommend4me.api.model.PairRow
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.duplicate.LoosePairs
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.wholly
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two works compared as the screen of the duplicates shows a pair — each with the values its screen gives it, compared
 * by what they share, its layers worked out as it is shown though no search kept it —; the pair as the search keeps it
 * the pair worked out loose; the pages of the pairs chosen in the database — by a title wholly alike, by the authors,
 * the open ones by the chance kept with them, the likeliest first, a pair answered struck out of them at once. Of every
 * page: the other scenarios' pairs are many, in the one application of the tests.
 */
class PairWindowSteps(
    private val stores: Stores,
    private val duplicates: DuplicatesController,
    private val items: ItemsController,
    private val listIndexes: ListIndexes,
) {
    /** The open pairs counted before a pair was answered. */
    private var openBefore = 0

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    private fun pair(type: String, a: ItemKey, b: ItemKey) =
        duplicates.getDuplicatePair(type, a.source, a.id, b.source, b.id).body!!

    /** The tags the screen gives a work: the user's yes, and the given not offered nor implied — sorted by name. */
    private fun given(work: ItemKey) =
        items
            .getItem(work.source, work.id)
            .body!!
            .allFacets
            .filter { it.editable && it.facet == TAGS }
            .flatMap { it.propertyValues }
            .filter { v ->
                v.corrected == FacetValueInfo.Corrected.ADDED ||
                    v.corrected == FacetValueInfo.Corrected.CONFIRMED ||
                    (v.corrected == null && v.offered != true && v.implied != true)
            }
            .map { it.name }
            .sorted()

    /** Asked either way round: the first of the pair the one of the first site. */
    @Then(
        "the window of the pair of {string} of {string} and {string} of {string} of {string} shows them in order, " +
            "the second titled {string}, unanswered, each with the tags its screen gives it"
    )
    fun compared(a: String, aSource: String, b: String, bSource: String, type: String, title: String) {
        val (x, y) = keyOf(aSource, a) to keyOf(bSource, b)
        val shown = pair(type, y, x)
        assertEquals(listOf(x, y), listOf(shown.first, shown.second).map { ItemKey(it.source, it.item) })
        assertEquals(title to null, shown.second.title to shown.answer)
        val tags = shown.rows.firstOrNull { it.key == TAGS }
        assertEquals(given(x), tags?.first?.propertyValues.orEmpty().map { it.name })
        assertEquals(given(y), tags?.second?.propertyValues.orEmpty().map { it.name })
        if (tags?.group == PairRow.Group.COMPARED)
            assertEquals(listOf(PairMeasure.Kind.VALUES), tags.measures.map { it.kind }, "$tags")
    }

    @Then(
        "the window of the pair of {string} of {string} and {string} of {string} of {string} finds their titles alike"
    )
    fun titlesAlike(a: String, aSource: String, b: String, bSource: String, type: String) {
        val title =
            pair(type, keyOf(bSource, b), keyOf(aSource, a))
                .rows
                .single { it.key == "title" }
                .measures
                .firstOrNull {
                    it.kind == PairMeasure.Kind.LETTERS
                }
        assertEquals(1.0, title?.value?.toDouble() ?: 0.0, ALIKE)
    }

    @Then("the index of the list of {string} holds the tags of the works {string} of {string} and {string} of {string}")
    fun indexed(type: String, a: String, aSource: String, b: String, bSource: String) {
        val listed = ListFacetValues.of(listIndexes.of(type), listOf(keyOf(aSource, a), keyOf(bSource, b)))
        assertTrue(listed.values.any { TAGS in it }, "the tags in the index: $listed")
    }

    @Then("the search of the duplicates of {string} keeps how rare the tag {string} of {string} is")
    fun rarity(type: String, tag: String, source: String) {
        val key = TagRepository.key(stores.type(type)!!.tags.bindingsOf(source, listOf(tag)).getValue(tag))
        assertTrue(stores.type(type)!!.duplicates.rarity.of(listOf("$TAGS:$key")).isNotEmpty(), "$TAGS:$key")
    }

    /** The pair the search kept of the two works: its title, values and authors as the pair worked out loose. */
    @Then(
        "the pair of {string} of {string} and {string} of {string} of {string} the search kept is as worked out loose"
    )
    fun keptLoose(a: String, aSource: String, b: String, bSource: String, type: String) {
        val t = stores.type(type)!!
        val own = setOf(keyOf(aSource, a), keyOf(bSource, b))
        val kept = buildList {
            wholly { reads -> t.duplicates.reads.forEach(reads) { add(it) } }
        }
            .first { setOf(it.first, it.second) == own }
        val worked =
            LoosePairs.candidate(t, t.duplicates.search()!!.encoder, kept.first, kept.second, listIndexes.of(type))!!
        assertEquals(kept.title, worked.title, ALIKE.toFloat())
        assertEquals(kept.facets.keys, worked.facets.keys)
        kept.facets.forEach { (k, v) -> assertEquals(v, worked.facets.getValue(k), ALIKE.toFloat(), k) }
        assertEquals(kept.sameAuthor, worked.sameAuthor)
    }

    /** Every pair of every page chosen so. */
    private fun chosen(type: String, open: Boolean, words: List<DuplicateVerdict>?, authors: Boolean, title: Boolean) =
        generateSequence(0) { it + PAGE }
            .map { duplicates.getDuplicates(type, open, it, PAGE, DuplicateSort.CHANCE, words, authors, title) }
            .map { it.body!!.pairs }
            .takeWhile { it.isNotEmpty() }
            .flatten()
            .toList()

    private fun named(p: DuplicatePair) = Triple(p.first.item, p.second.item, p.first.source + p.second.source)

    @Then("the open pairs of {string} chosen by a title wholly alike are every one of those alike, fewer than all")
    fun byTitle(type: String) {
        val every = chosen(type, true, null, authors = false, title = false)
        val alike = every.filter { it.first.title.trim().equals(it.second.title.trim(), ignoreCase = true) }
        assertEquals(
            alike.map(::named).toSet(),
            chosen(type, true, null, authors = false, title = true).map(::named).toSet(),
        )
        assertTrue(alike.size < every.size)
    }

    @Then("the open pairs of {string} chosen by the authors are each of one author")
    fun byAuthors(type: String) =
        assertTrue(chosen(type, true, null, authors = true, title = false).all { it.sameAuthor })

    private fun firstOpen(type: String): DuplicatePage =
        duplicates.getDuplicates(type, true, 0, PAGE, DuplicateSort.CHANCE, null, false, false).body!!

    private fun has(pairs: List<DuplicatePair>, a: ItemKey, b: ItemKey) = pairs.any {
        setOf(ItemKey(it.first.source, it.first.item), ItemKey(it.second.source, it.second.item)) == setOf(a, b)
    }

    /** The first page of the open pairs a page at most, the likeliest first; the pair among every page of them. */
    @Then(
        "the open pairs of {string} are the likeliest first, the works {string} of {string} and {string} of {string} " +
            "among them"
    )
    fun likeliestFirst(type: String, a: String, aSource: String, b: String, bSource: String) {
        val first = firstOpen(type)
        assertEquals(minOf(first.total, PAGE), first.pairs.size)
        val chances = first.pairs.map { it.chance!!.toDouble() }
        assertEquals(chances.sortedDescending(), chances, "the likeliest first")
        assertTrue(has(chosen(type, true, null, false, false), keyOf(aSource, a), keyOf(bSource, b)))
        openBefore = first.total
    }

    @Then(
        "the works {string} of {string} and {string} of {string} of {string} are struck out of the open pairs, one " +
            "fewer, among those said different"
    )
    fun struckOut(a: String, aSource: String, b: String, bSource: String, type: String) {
        val (x, y) = keyOf(aSource, a) to keyOf(bSource, b)
        assertTrue(!has(chosen(type, true, null, false, false), x, y), "struck out of the open pairs")
        assertEquals(openBefore - 1, firstOpen(type).total)
        assertTrue(has(chosen(type, false, listOf(DuplicateVerdict.DIFFERENT), false, false), x, y))
    }

    @Then("the works {string} of {string} and {string} of {string} of {string} are among the open pairs")
    fun open(a: String, aSource: String, b: String, bSource: String, type: String) =
        assertTrue(has(chosen(type, true, null, false, false), keyOf(aSource, a), keyOf(bSource, b)))

    @Then("the works {string} of {string} and {string} of {string} of {string} are no open pair")
    fun notOpen(a: String, aSource: String, b: String, bSource: String, type: String) =
        assertTrue(!has(chosen(type, true, null, false, false), keyOf(aSource, a), keyOf(bSource, b)))

    private companion object {
        const val TAGS = "tags"

        /** The pairs of a page: the largest the server gives. */
        const val PAGE = 200

        /** Alike but for the last digits. */
        const val ALIKE = 1e-3
    }
}
