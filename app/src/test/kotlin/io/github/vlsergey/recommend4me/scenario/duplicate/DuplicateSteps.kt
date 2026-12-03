package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.WorkPairJournalEntry
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/** The user's word on two works of the sites, as the page of the duplicates takes it, and the journal of the words. */
class DuplicateSteps(
    private val stores: Stores,
    private val duplicates: DuplicatesController,
    private val background: HeldBackground,
) {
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
    }
}
