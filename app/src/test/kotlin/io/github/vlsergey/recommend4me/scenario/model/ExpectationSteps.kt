package io.github.vlsergey.recommend4me.scenario.model

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.item.ExplanationController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus

/**
 * What a work is expected to be, as its screen and its site's page tell it: the grade expected and the chance of its
 * interest, the expectation told part by part, what a model that had not seen it says; and the list of the works by how
 * far each grade is from what was expected, or of a range of age ratings.
 */
class ExpectationSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val explanations: ExplanationController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * What the work's screen tells of its expectation, a row a fact: "grade expected" and "chance of interest" (some,
     * none); "explained" — "part by part, the strongest first", every part and feature by the key of its label —; of a
     * "part <key of its label>", "by its values" — its features, the first its own value —; "on its site's page" — "by
     * the parts alone" —; "the model that had not seen it" — "being fitted" in the queue, "explaining it", "none" of a
     * work not graded.
     */
    @Then("the expectation of the work {string} of {string} shows:")
    fun shows(work: String, source: String, facts: Map<String, String>) {
        val id = idOf(source, work)
        facts.forEach { (fact, expected) ->
            val told =
                when {
                    fact == "grade expected" -> some(items.getItemPrediction(source, id).body!!.prediction != null)
                    fact == "interest by the model" ->
                        some(items.getItemPrediction(source, id).body!!.modelInterest != null)
                    fact == "explained" -> explained(source, id)
                    fact.startsWith(PART) -> part(source, id, fact.removePrefix(PART))
                    fact == "on its site's page" -> onPage(source, id)
                    fact == "the model that had not seen it" -> heldOut(source, id)
                    else -> error("no fact \"$fact\" of a work's expectation")
                }
            assertEquals(expected, told, fact)
        }
    }

    private fun explained(source: String, id: Long): String {
        val explained = items.getItemPrediction(source, id).body!!.explanation
        val keyed = explained.all { g -> ':' in g.labelKey && g.features.all { ':' in it.labelKey } }
        val strongestFirst = explained.zipWithNext().all { (a, b) -> abs(a.contribution) >= abs(b.contribution) }
        return when {
            explained.isEmpty() -> "none"
            keyed && strongestFirst -> "part by part, the strongest first"
            else -> "$explained"
        }
    }

    /** A part of the explanation: its features, the first of the part's own label, a value as the data names it. */
    private fun part(source: String, id: Long, label: String): String {
        val part = items.getItemPrediction(source, id).body!!.explanation.singleOrNull { it.labelKey == label }
        val first = part?.features?.firstOrNull()
        return when {
            part == null -> "none"
            first != null && first.labelKey == label && first.value != null -> "by its values"
            else -> "$part"
        }
    }

    private fun onPage(source: String, id: Long): String {
        val onPage = explanations.getExplanation(source, id).body!!
        return if (onPage.isNotEmpty() && onPage.all { it.features.isEmpty() }) "by the parts alone" else "$onPage"
    }

    /** Asked for, the model that had not seen the work fitted in the queue: the request answers so, not waiting. */
    private fun heldOut(source: String, id: Long): String {
        val heldOut = explanations.getHeldOut(source, id)
        return when (heldOut.statusCode) {
            HttpStatus.ACCEPTED -> "being fitted"
            HttpStatus.NO_CONTENT -> "none"
            HttpStatus.OK -> if (heldOut.body!!.explanation.isNotEmpty()) "explaining it" else "explaining nothing"
            else -> "${heldOut.statusCode}"
        }
    }

    private fun some(fact: Boolean) = if (fact) "some" else "none"

    /**
     * Every list of the rows has works: "sorted by surprise" — by how far each grade is from what the model, not taught
     * it, expected —, "of the age ratings <from> to <to>" — the steps between them alone.
     */
    @Then("the list of the works of {string} has works:")
    fun listed(type: String, lists: List<String>) = lists.forEach { list ->
        val query =
            when {
                list == "sorted by surprise" -> ItemQuery(view = ItemView.ALL, sort = ItemSort.SURPRISE)
                list.startsWith(RATED) -> {
                    val (from, to) = list.removePrefix(RATED).split(" to ")
                    ItemQuery(facets = listOf(FacetChoice(facet = AgeRating.KEY, from = from, to = to)))
                }
                else -> error("no list \"$list\"")
            }
        assertTrue(items.page(type, query).items.isNotEmpty(), list)
    }

    private companion object {
        const val PART = "part "
        const val RATED = "of the age ratings "
    }
}
