package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.DuplicatePage
import io.github.vlsergey.recommend4me.api.model.DuplicatePair
import io.github.vlsergey.recommend4me.api.model.DuplicateSort
import io.github.vlsergey.recommend4me.api.model.DuplicateVerdict
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The screen of the duplicates: the pairs of a tab — the open ones, or those of a word said —, chosen in the database
 * by a title wholly alike or by the authors, ordered by the likeliest first or by the formula of the list. Of every
 * page: the other scenarios' pairs are many, in the one application of the tests.
 */
class DuplicateScreenSteps(private val stores: Stores, private val duplicates: DuplicatesController) {
    /** How many pairs every choice of the pairs showed last. */
    private val totals = HashMap<String, Int>()

    private fun keyOf(named: String): ItemKey {
        val source = named.substringAfterLast(" of ")
        val work = named.substringBeforeLast(" of ")
        return ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))
    }

    /**
     * What the screen is asked for: "open" or "said <WORD>", and "by the formula", "of a title alike", "of one author".
     */
    private data class Choice(
        val open: Boolean,
        val words: List<DuplicateVerdict>?,
        val sort: DuplicateSort,
        val authors: Boolean,
        val title: Boolean,
    )

    private fun choiceOf(chosen: String): Choice {
        val words = chosen.substringAfter("said ", "").substringBefore(',').takeIf { it.isNotEmpty() }
        val sort = if ("by the formula" in chosen) DuplicateSort.FORMULA else DuplicateSort.CHANCE
        val verdicts = words?.let { listOf(DuplicateVerdict.valueOf(it)) }
        return Choice(
            chosen.startsWith("open"),
            verdicts,
            sort,
            "of one author" in chosen,
            "of a title alike" in chosen,
        )
    }

    private fun page(type: String, c: Choice, offset: Int): DuplicatePage =
        duplicates.getDuplicates(type, c.open, offset, PAGE, c.sort, c.words, c.authors, c.title).body!!

    /** Every pair of every page chosen so. */
    private fun every(type: String, c: Choice) =
        generateSequence(0) { it + PAGE }
            .map { page(type, c, it).pairs }
            .takeWhile { it.isNotEmpty() }
            .flatten()
            .toList()

    private fun keysOf(p: DuplicatePair) =
        setOf(ItemKey(p.first.source, p.first.item), ItemKey(p.second.source, p.second.item))

    /**
     * The pairs the screen of the duplicates shows, chosen as [chosen] says, a row a pair — `| first | second | listed
     * |`, "listed" yes or no —; whatever is chosen, every pair is what it was chosen by: the open ones the likeliest
     * first, a page full of them; of a title alike every open one alike and no other, fewer than every open one; of one
     * author each of one.
     */
    @Then("the duplicates of {string} chosen {string} show:")
    fun show(type: String, chosen: String, rows: DataTable) {
        val choice = choiceOf(chosen)
        val pairs = every(type, choice)
        rows.asMaps().forEach { row ->
            val listed = pairOf(row) in pairs.map(::keysOf)
            assertEquals(row["listed"] ?: "yes", if (listed) "yes" else "no", "$row among ${pairs.size}")
        }
        val first = page(type, choice, 0)
        totals[chosen] = first.total
        if (choice.open && choice.sort == DuplicateSort.CHANCE) likeliestFirst(first)
        if (choice.title) titlesAlike(type, choice, pairs)
        if (choice.authors) assertTrue(pairs.all { it.sameAuthor }, "each of one author")
    }

    private fun pairOf(row: Map<String?, String?>) = setOf(keyOf(row["first"]!!), keyOf(row["second"]!!))

    private fun likeliestFirst(first: DuplicatePage) {
        assertEquals(minOf(first.total, PAGE), first.pairs.size)
        val chances = first.pairs.map { it.chance!!.toDouble() }
        assertEquals(chances.sortedDescending(), chances, "the likeliest first")
    }

    private fun titlesAlike(type: String, choice: Choice, pairs: List<DuplicatePair>) {
        val all = every(type, choice.copy(authors = false, title = false))
        val alike = all.filter { it.first.title.trim().equals(it.second.title.trim(), ignoreCase = true) }
        assertEquals(alike.map(::keysOf).toSet(), pairs.map(::keysOf).toSet())
        assertTrue(alike.size < all.size, "fewer than every pair")
    }

    @Then("the duplicates of {string} chosen {string} are {int} fewer than when last shown")
    fun fewer(type: String, chosen: String, fewer: Int) =
        assertEquals(totals.getValue(chosen) - fewer, page(type, choiceOf(chosen), 0).total)

    private companion object {
        /** The pairs of a page: the largest the server gives. */
        const val PAGE = 200
    }
}
