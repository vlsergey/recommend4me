package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/** The user's word on two works of the sites, as the page of the duplicates takes it. */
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
    fun oneWork(a: String, aSource: String, b: String, bSource: String, type: String) {
        val answer = DuplicateAnswer(refOf(aSource, a), refOf(bSource, b), DuplicateAnswer.Verdict.SAME)
        assertEquals(204, duplicates.answerDuplicate(type, answer).statusCode.value())
        background.run()
    }
}
