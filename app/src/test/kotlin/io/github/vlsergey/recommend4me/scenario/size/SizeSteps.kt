package io.github.vlsergey.recommend4me.scenario.size

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.part.CharClasses
import io.github.vlsergey.recommend4me.size.CharRule
import io.github.vlsergey.recommend4me.size.WordsPerChar
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The sizes of the works: what a site states of them, as the list is filtered by it, and the model of the words to a
 * character learnt of every source of it, as the explanation of a work's grade tells it.
 */
class SizeSteps(
    private val stores: Stores,
    private val items: ItemsController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * The works of the [source] the list of the [type] shows filtered by its number [what] of [from] to [to], a row a
     * work: `| work | listed |`, "listed" yes or no.
     */
    @Then("the list of {string} of {int} to {int} {word} of {string} shows:")
    fun listed(type: String, from: Int, to: Int, what: String, source: String, rows: DataTable) {
        val listed = within(type, from, to, what, source)
        rows.asMaps().forEach { row ->
            val shown = if (idOf(source, row["work"]!!) in listed) "yes" else "no"
            assertEquals(row["listed"] ?: "yes", shown, "${row["work"]} of $from..$to $what")
        }
    }

    /** The works of the [source] the list of the [type] shows of [from] to [to] of its number [what]. */
    private fun within(type: String, from: Int, to: Int, what: String, source: String): List<Long> {
        val s = stores.source(source)!!
        val id = FeatureNames.numberId(s.source, s.schema.numbers.single { it.key == what })
        val page =
            items.page(type, ItemQuery(ranges = listOf("$id=$from..$to"), sources = listOf(source), limit = LISTED))
        return page.items.map { it.item }
    }

    @Then(
        "the model of the words to a character of {string} learnt how {string} counts the characters and what the " +
            "authors' other texts tell"
    )
    fun learnt(type: String, source: String) {
        val weights = stores.type(type)!!.sizes.weights()
        CharClasses.NAMES.indices.forEach { k ->
            assertNotNull(weights[CharRule.nameOf(source, k)], "how $source counts ${CharClasses.NAMES[k]}")
        }
        assertTrue(WordsPerChar.TEXT_FEATURES.any { (weights[it] ?: 0.0) != 0.0 }, "the authors' texts: $weights")
    }

    /** The explanation of the work's grade expected tells what its words, as its site states them, move it by. */
    @Then("the explanation of the work {string} of {string} tells what its {word} move it by")
    fun explained(work: String, source: String, what: String) {
        val number = FeatureNames.number(what)
        val explanation = items.getItem(source, idOf(source, work)).body!!.explanation
        val feature =
            explanation.flatMap { it.features }.singleOrNull { it.feature == number }
                ?: error("$number among ${explanation.flatMap { g -> g.features.map { it.feature } }}")
        assertTrue(feature.present && feature.labelKey.isNotBlank(), "$feature")
    }

    companion object {
        /** The content type of the scenario and its sites: one states the words of a work, the other its characters. */
        const val TYPE = "sized"
        const val SITE_A = "sizeda"
        const val SITE_B = "sizedb"

        /** The works of a page of the list read: every work of the scenario's sites. */
        private const val LISTED = 200
    }
}
