package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.SearchFit
import io.github.vlsergey.recommend4me.api.model.SearchJudgment
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/**
 * The user's word on a snippet a search showed — whole, in part, not at all — never on the work whole: two snippets of
 * one work judged apart, one line however typed, a word taken back when pressed again. Learnt and measured in the
 * queue, as every model is, and kept: the quality asked reads what was kept; on the page of the models the search is a
 * model as every other, stale once a snippet is judged after it was learnt.
 */
class JudgmentSteps(
    private val stores: Stores,
    private val search: SearchController,
    private val models: ModelsController,
) {
    private fun judge(query: String, source: String, item: Long, text: String, fit: String) =
        search.judgeSearch(
            stores.typeOf(source).id,
            SearchJudgment(query, source, item, field = "annotation", text = text, fit = FITS.getValue(fit)),
        )

    private fun searchModel(type: String) = models.listModels(type).body!!.single { it.kind == ModelState.Kind.SEARCH }

    /** The user's word on the snippet of the work's annotation: "fits", "partly", "not", or "nothing" taken back. */
    @When("the user judges the snippet {string} of the work {string} of {string} shown for {string}: {word}")
    fun judged(text: String, work: String, source: String, query: String, fit: String) {
        judge(query, source, stores.source(source)!!.items.idOf(work)!!, text, fit)
    }

    @When("the user judges the snippet {string} of a work {string} has not, shown for {string}: {word}")
    fun judgedAbsent(text: String, source: String, query: String, fit: String) {
        judge(query, source, Long.MAX_VALUE, text, fit)
    }

    @Then("the search of {string} is told judged of the line {string} alone: {int} relevant, {int} partly, {int} not")
    fun quality(type: String, line: String, relevant: Int, partly: Int, irrelevant: Int) {
        val queries = search.getSearchQuality(type).body!!.queries
        assertEquals(listOf(line), queries.map { it.query })
        val told = queries.single()
        assertEquals(Triple(relevant, partly, irrelevant), Triple(told.relevant, told.partly, told.irrelevant))
    }

    @Then("the search of {string} is a model learnt of {int} line(s) on the page of the models, not stale")
    fun learnt(type: String, lines: Int) = assertEquals(lines to false, searchModel(type).let { it.items to it.stale })

    @Then("the search of {string} is a stale model on the page of the models")
    fun stale(type: String) = assertEquals(true, searchModel(type).stale)

    @Then("the search of {string} is a model not stale on the page of the models")
    fun fresh(type: String) = assertEquals(false, searchModel(type).stale)

    private companion object {
        val FITS =
            mapOf("fits" to SearchFit.FITS, "partly" to SearchFit.PARTLY, "not" to SearchFit.NOT, "nothing" to null)
    }
}
