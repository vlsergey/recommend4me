package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.DuplicatePair
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The user's word on a pair of works as the application keeps it: carried across the works it makes one — said of one
 * of two works one, of the other; said before two were one, of the work that joins them; taken back of every pair of
 * the two works' groups —; taken back when the site puts the two in one series and refused while the series holds them,
 * in the journal so; every word in the journal, the newest undone giving the pair the word before, an older one not.
 */
class PairWordSteps(
    private val stores: Stores,
    private val duplicates: DuplicatesController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    /** The id of the oldest word on the pair as the newest was undone: one that cannot be undone. */
    private var older: Long? = null

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    private fun links(type: String) = stores.type(type)!!.links

    private fun answer(type: String, a: ItemKey, b: ItemKey, verdict: DuplicateAnswer.Verdict) =
        duplicates.answerDuplicate(type, DuplicateAnswer(ItemRef(a.source, a.id), ItemRef(b.source, b.id), verdict))

    @When("the user says the work {string} of {string} is a translation of the work {string} of {string} of {string}")
    fun translation(a: String, aSource: String, b: String, bSource: String, type: String) {
        answer(type, keyOf(aSource, a), keyOf(bSource, b), DuplicateAnswer.Verdict.TRANSLATION)
        background.run()
    }

    /**
     * The word the user said of the pair itself, or of a pair of the works it joins: not what the series make of it.
     */
    @Then("the user's word on the works {string} of {string} and {string} of {string} of {string} is {string}")
    fun word(a: String, aSource: String, b: String, bSource: String, type: String, word: String) =
        assertEquals(word, links(type).word(keyOf(aSource, a), keyOf(bSource, b), Instant.now()))

    @Then("the user's word on the works {string} of {string} and {string} of {string} of {string} is none")
    fun noWord(a: String, aSource: String, b: String, bSource: String, type: String) =
        assertEquals(null, links(type).word(keyOf(aSource, a), keyOf(bSource, b), Instant.now()))

    @Then("the works {string} of {string} and {string} of {string} of {string} are related as {string}")
    fun related(a: String, aSource: String, b: String, bSource: String, type: String, relation: String) {
        val links = links(type)
        assertEquals(relation, links.relations()[links.ordered(keyOf(aSource, a), keyOf(bSource, b))])
    }

    @Then("the works {string} of {string} and {string} of {string} of {string} are related as nothing")
    fun unrelated(a: String, aSource: String, b: String, bSource: String, type: String) {
        val links = links(type)
        assertEquals(null, links.relations()[links.ordered(keyOf(aSource, a), keyOf(bSource, b))])
    }

    @Then("the works {string} of {string} and {string} of {string} of {string} are told different")
    fun different(a: String, aSource: String, b: String, bSource: String, type: String) {
        val links = links(type)
        assertTrue(links.ordered(keyOf(aSource, a), keyOf(bSource, b)) in links.distincts())
    }

    /** The window of the work: the works related to it, and every site's item of it. */
    @Then("the screen of the work {string} of {string} shows it of the items {string}, related to {string}")
    fun screen(work: String, source: String, sites: String, relations: String) {
        val window = items.getItem(source, keyOf(source, work).id).body!!
        fun keys(works: String) =
            works.split(", ").filter { it.isNotEmpty() }.map { it.split(" of ").let { (w, s) -> keyOf(s, w) } }
        assertEquals(keys(sites).toSet(), window.sites.map { ItemKey(it.source, it.item) }.toSet())
        assertEquals(keys(relations), window.relations.map { ItemKey(it.source, it.item) })
    }

    @Then("the pairs of a work the site {string} has not are refused, alone or with the work {string} of {string}")
    fun noSuchWork(source: String, work: String, workSource: String) {
        val other = keyOf(workSource, work)
        assertNotFound(Refusal.NO_SUCH_ITEM) { duplicates.getItemDuplicates(source, ABSENT) }
        assertNotFound(Refusal.NO_SUCH_ITEM) {
            duplicates.getDuplicatePair(stores.typeOf(other.source).id, source, ABSENT, other.source, other.id)
        }
    }

    /** The site put the two in one series: the window shows them so, the series' word, not the user's. */
    @Then("the window of the pair of {string} of {string} and {string} of {string} of {string} shows the site's series")
    fun ofSeries(a: String, aSource: String, b: String, bSource: String, type: String) {
        val (x, y) = keyOf(aSource, a) to keyOf(bSource, b)
        val shown = duplicates.getDuplicatePair(type, x.source, x.id, y.source, y.id).body!!
        assertEquals(DuplicatePair.Answer.SERIES to true, shown.answer to shown.derived)
    }

    @Then(
        "the journal of {string} tells the word {string} on {string} of {string} and {string} of {string} taken back " +
            "for the site's series"
    )
    fun takenForSeries(type: String, before: String, a: String, aSource: String, b: String, bSource: String) {
        val pair = setOf(keyOf(aSource, a), keyOf(bSource, b))
        val taken = links(type).typeJournal.page(0, JOURNAL).first { setOf(it.first, it.second) == pair }
        assertTrue(taken.ofSeries && taken.answer == null && taken.before == before, taken.toString())
    }

    @Then("saying the works {string} of {string} and {string} of {string} of {string} different is refused: {string}")
    fun refused(a: String, aSource: String, b: String, bSource: String, type: String, code: String) {
        val refused =
            assertFailsWith<Refused> {
                answer(type, keyOf(aSource, a), keyOf(bSource, b), DuplicateAnswer.Verdict.DIFFERENT)
            }
        assertEquals(code, refused.refusal.code)
    }

    /** The words of the journal on the two works, the newest first, as the user said them. */
    private fun journal(type: String, a: ItemKey, b: ItemKey) =
        duplicates.getDuplicateJournal(type, 0, JOURNAL).body!!.words.filter {
            it.first.item == a.id && it.second.item == b.id
        }

    /** [words]: "<answer> after <before>" by commas, the newest first, "none" of no word. */
    @Then(
        "the journal of {string} tells of the works {string} of {string} and {string} of {string} the words " +
            "{string}, the newest alone to undo, titled {string}"
    )
    fun told(type: String, a: String, aSource: String, b: String, bSource: String, words: String, title: String) {
        val told = journal(type, keyOf(aSource, a), keyOf(bSource, b))
        assertEquals(
            words.split(", ").map { it.split(" after ").let { (x, y) -> x to y } },
            told.map { (it.answer?.name ?: "none") to (it.before?.name ?: "none") },
        )
        assertEquals(listOf(true) + List(told.size - 1) { false }, told.map { it.undoable })
        assertEquals(title, told.first().first.title)
    }

    @Then("the newest word of {string} on the works {string} of {string} and {string} of {string} is {string}")
    fun newest(type: String, a: String, aSource: String, b: String, bSource: String, word: String) {
        val newest = journal(type, keyOf(aSource, a), keyOf(bSource, b)).first()
        assertEquals(word, "${newest.answer?.name ?: "none"} after ${newest.before?.name ?: "none"}")
    }

    /** The newest word undone: a word of the journal itself; the oldest kept to try undoing. */
    @When("the user undoes the newest word on the works {string} of {string} and {string} of {string} of {string}")
    fun undoes(a: String, aSource: String, b: String, bSource: String, type: String) {
        val told = journal(type, keyOf(aSource, a), keyOf(bSource, b))
        older = told.last().id
        duplicates.undoDuplicateWord(type, told.first().id)
    }

    @Then("undoing the word that was the oldest then, of {string}, is refused")
    fun olderRefused(type: String) {
        assertFailsWith<Refused> { duplicates.undoDuplicateWord(type, older!!) }
    }

    private companion object {
        /** The words of the journal read: the scenario's own are among the newest. */
        const val JOURNAL = 200

        /** A number no work of the tests is. */
        const val ABSENT = Long.MAX_VALUE
    }
}
