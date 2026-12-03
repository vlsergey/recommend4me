package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.DuplicateSort
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.WorkPairJournalEntry
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The user's word on two works of the sites, as the page of the duplicates takes it, and the journal of the words. */
class DuplicateSteps(
    private val stores: Stores,
    private val duplicates: DuplicatesController,
    private val background: HeldBackground,
    private val pairModels: PairModels,
    private val models: ModelsController,
) {
    /** The plugin of the works' pairs before the scenario chose one: what it chooses back. */
    private var before: String? = null

    @Then("the open pairs of {string} list the works {string} of {string} and {string} of {string}")
    fun openPair(type: String, a: String, aSource: String, b: String, bSource: String) {
        val wanted = setOf(refOf(aSource, a), refOf(bSource, b))
        val page = duplicates.getDuplicates(type, true, 0, PAGE, DuplicateSort.FORMULA, null, false, false).body!!
        val pairs =
            page.pairs.map { setOf(ItemRef(it.first.source, it.first.item), ItemRef(it.second.source, it.second.item)) }
        assertTrue(wanted in pairs, "$wanted among ${page.pairs.size} of ${page.total}")
    }

    /** The window of the pair of the two works, of authors not told one, tells how close the authors are. */
    @Then(
        "the window of the pair of {string} of {string} and {string} of {string} of {string} tells how close their " +
            "authors are"
    )
    fun authorsKin(a: String, aSource: String, b: String, bSource: String, type: String) {
        val x = refOf(aSource, a)
        val y = refOf(bSource, b)
        val pair = duplicates.getDuplicatePair(type, x.source, x.item, y.source, y.item).body!!
        assertTrue(!pair.sameAuthor && pair.rows.any { r -> r.measures.any { it.kin != null } }, "$pair")
    }

    @Then("the work {string} of {string} is paired with the work {string} of {string}")
    fun pairedWith(a: String, aSource: String, b: String, bSource: String) {
        val own = refOf(aSource, a)
        val pairs = duplicates.getItemDuplicates(own.source, own.item).body!!
        val other = refOf(bSource, b)
        assertTrue(
            pairs.any {
                ItemRef(it.second.source, it.second.item) == other || ItemRef(it.first.source, it.first.item) == other
            },
            "$pairs",
        )
    }

    @When("the user chooses the plugin {string} for the works' pairs of {string}")
    fun chosen(plugin: String, type: String) {
        before = pairModels.workScorer(type)?.id
        assertEquals(204, duplicates.choosePairMethod(type, MethodChoice(plugin)).statusCode.value())
        assertEquals(plugin, pairModels.workScorer(type)?.id)
        background.run()
    }

    @Then("a plugin {string} for the works' pairs of {string} is refused")
    fun refused(plugin: String, type: String) =
        assertEquals(404, duplicates.choosePairMethod(type, MethodChoice(plugin)).statusCode.value())

    @When("the user has the models of the works' pairs of {string} fitted again")
    fun fitted(type: String) {
        assertEquals(204, duplicates.fitPairModels(type).statusCode.value())
        background.run()
    }

    @When("the user chooses back the plugin the works' pairs of {string} had")
    fun chosenBack(type: String) {
        val plugin = before ?: return
        assertEquals(204, duplicates.choosePairMethod(type, MethodChoice(plugin)).statusCode.value())
        background.run()
    }

    private fun refOf(source: String, work: String) =
        ItemRef(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    @When("the user looks for the works' duplicates of {string}")
    fun search(type: String) {
        assertEquals(202, duplicates.searchDuplicates(type).statusCode.value())
        background.run()
    }

    @When("the user says the work {string} of {string} and the work {string} of {string} of {string} are one work")
    fun oneWork(a: String, aSource: String, b: String, bSource: String, type: String) =
        sayOneWork(DuplicateAnswer(refOf(aSource, a), refOf(bSource, b), DuplicateAnswer.Verdict.SAME), type)

    @When("the user says the work {string} of {string} and the work {string} of {string} of {string} are of one series")
    fun oneSeries(a: String, aSource: String, b: String, bSource: String, type: String) =
        sayOneWork(DuplicateAnswer(refOf(aSource, a), refOf(bSource, b), DuplicateAnswer.Verdict.SERIES), type)

    @When("the user says the work {string} of {string} and the work {string} of {string} of {string} are different")
    fun different(a: String, aSource: String, b: String, bSource: String, type: String) =
        sayOneWork(DuplicateAnswer(refOf(aSource, a), refOf(bSource, b), DuplicateAnswer.Verdict.DIFFERENT), type)

    /**
     * The model of the works' pairs as the page of the models shows it: the chances told by the scorer chosen, learnt
     * of the pairs answered, its concordance of those held out measured.
     */
    @Then("the chances of the works' pairs of {string} are told by the scorer chosen, of a concordance measured")
    fun toldByScorer(type: String) {
        val pairs = models.listModels(type).body!!.single { it.id == "pairs" }
        assertEquals(pairModels.workScorer(type)?.id, pairs.method)
        assertTrue(pairs.quality?.value?.let { it in 0.0..1.0 } == true, "$pairs")
        assertEquals(false, pairs.stale, "$pairs")
    }

    @When("the model {string} says the works {string} of {string} and {string} of {string} of {string} are one work")
    fun oneWorkByModel(model: String, a: String, aSource: String, b: String, bSource: String, type: String) =
        sayOneWork(
            DuplicateAnswer(refOf(aSource, a), refOf(bSource, b), DuplicateAnswer.Verdict.SAME, saidBy = model),
            type,
        )

    private fun sayOneWork(answer: DuplicateAnswer, type: String) {
        assertEquals(204, duplicates.answerDuplicate(type, answer).statusCode.value())
        background.run()
    }

    @Then("the journal of {string} tells the word on {string} of {string} and {string} of {string} said by {string}")
    fun saidByModel(type: String, a: String, aSource: String, b: String, bSource: String, model: String) =
        assertEquals(model, newestOn(type, refOf(aSource, a), refOf(bSource, b)).saidBy)

    @Then("the journal of {string} tells the word on {string} of {string} and {string} of {string} said by the user")
    fun saidByUser(type: String, a: String, aSource: String, b: String, bSource: String) =
        assertEquals(null, newestOn(type, refOf(aSource, a), refOf(bSource, b)).saidBy)

    /** The newest word of the journal of the [type] on the two works, either way round. */
    private fun newestOn(type: String, a: ItemRef, b: ItemRef): WorkPairJournalEntry {
        val pair = setOf(a, b)
        return duplicates.getDuplicateJournal(type, 0, JOURNAL_PAGE).body!!.words.first {
            setOf(ItemRef(it.first.source, it.first.item), ItemRef(it.second.source, it.second.item)) == pair
        }
    }

    private companion object {
        /** The words of the journal read: the scenario's own are among the newest. */
        const val JOURNAL_PAGE = 200

        /** The pairs of one page read: every pair of the scenarios' few works. */
        const val PAGE = 500
    }
}
