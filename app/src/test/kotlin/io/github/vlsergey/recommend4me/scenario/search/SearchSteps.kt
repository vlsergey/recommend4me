package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.item.SearchController
import kotlin.test.assertEquals

/** The search of a content type as the user asks of it. */
class SearchSteps(private val search: SearchController) {
    @When("the user has the search of {string} learn anew")
    fun learnAnew(type: String) = assertEquals(204, search.fitSearch(type).statusCode.value())
}
