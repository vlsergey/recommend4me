package io.github.vlsergey.recommend4me.scenario.stage

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The stages of the tasks over the works as the user sees what they made: a text a site or the user changes reaches the
 * index of the list and the vectors of the work, and the search finds the work by what it says now — by its words, by
 * meaning —, by what it said before no more.
 */
class WorkStageSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    /** The texts of the works of the [type] encoded, as the background encodes them after their change. */
    @When("the texts' vectors of {string} are encoded")
    fun encoded(type: String) {
        check(stores.type(type) != null) { "no content type $type" }
        background.run()
    }

    /**
     * Whether the search of the works of the [type] by the [line] finds the work, and how, as the list shows it: "by
     * its words", "by meaning" (alone, of no word of the line in its texts), "no"; "not by its words" either of the
     * last two, of a line whose closeness by meaning is measured against the rest of the catalogue.
     */
    @Then("the search of {string} by {string} finds the work {string} of {string}: {}")
    fun finds(type: String, line: String, work: String, source: String, how: String) {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        val found = items.page(type, ItemQuery(search = line, sort = ItemSort.SCORE)).items
        val match = found.firstOrNull { it.source == source && it.item == id }
        val told =
            when {
                match == null -> NO
                match.searchMatch?.byMeaning == true -> BY_MEANING
                else -> BY_WORDS
            }
        if (how == NOT_BY_WORDS) assertNotEquals(BY_WORDS, told, "$work of $source by \"$line\": ${match?.searchMatch}")
        else assertEquals(how, told, "$work of $source by \"$line\": ${match?.searchMatch}")
    }

    private companion object {
        const val NO = "no"
        const val BY_MEANING = "by meaning"
        const val BY_WORDS = "by its words"
        const val NOT_BY_WORDS = "not by its words"
    }
}
