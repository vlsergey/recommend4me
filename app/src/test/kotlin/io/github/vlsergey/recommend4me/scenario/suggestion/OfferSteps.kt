package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.scenario.character.characterRef
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * What a work is offered of a field by the model: the values its screen shows the model gives it, and those "…" offers
 * after them, each with its chance — of every value, as the field is learnt of the user's answers on it alone.
 */
class OfferSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val suggestions: SuggestionsController,
) {
    /** A value offered: its key, its name, its chance; whether the model gives it the work, and whether likely. */
    private data class Offered(
        val key: String,
        val name: String,
        val chance: Double?,
        val given: Boolean,
        val likely: Boolean?,
    )

    /** The chances noted of a work's field, by the values' names. */
    private val noted = HashMap<Triple<String, String, String>, Map<String, Double?>>()

    private fun offered(source: String, work: String, field: String): List<Offered> {
        val id = assertNotNull(stores.source(source)?.items?.idOf(work), "$source has no work $work")
        val shown = items.getItem(source, id).body!!.allFacets.find { it.facet == field }?.propertyValues.orEmpty()
        val more = suggestions.getCandidates(source, id, field, ALL, null, null).body.orEmpty()
        return shown
            .filter { it.inferred == true }
            .map { Offered(refOf(field, it.key), it.name, it.chance, it.offered != true, it.likely) } +
            more.map { Offered(refOf(field, it.key), it.name ?: it.key, it.chance, false, null) }
    }

    /** The key of a value as a scenario names it: a character by its entry or name, a pairing by its two. */
    private fun refOf(field: String, key: String) = stores.characterRef(field, key)

    /** Whether the value [offered] is the one a scenario names [value]: by its key, or its name in any case. */
    private fun named(offered: Offered, value: String) =
        offered.key.equals(value, ignoreCase = true) || offered.name.equals(value, ignoreCase = true)

    /**
     * The values of the field offered the work, a row a value — by its name or its key; "the one given" the model gives
     * the work; "every one" offered — and its chance: "above <another's name>", "below even odds" (or not offered at
     * all), "some" (offered with a chance), "none" (not offered at all), "unlikely" (given, not likely), "noted"
     * (noting them), "as noted" (each within the hundredth of the chance noted).
     */
    @Then("the work {string} of {string} is offered its {word}:")
    fun offers(work: String, source: String, field: String, rows: DataTable) {
        val offered = offered(source, work, field)
        rows.asLists().forEach { (value, chance) ->
            val expected = chance.orEmpty()
            when {
                value == "every one" -> everyOne(Triple(work, source, field), offered, expected)
                value == "the one given" -> {
                    check(expected == "unlikely") { "no chance \"$expected\" of the value given" }
                    assertEquals(listOf(false), offered.filter { it.given }.map { it.likely }, "$offered")
                }
                else -> one(value.orEmpty(), offered, expected)
            }
        }
    }

    private fun one(value: String, offered: List<Offered>, chance: String) {
        fun chanceOf(name: String) = offered.find { named(it, name) }?.chance
        val of = chanceOf(value)
        when {
            chance.startsWith(ABOVE) -> {
                val other = chance.removePrefix(ABOVE)
                val a = assertNotNull(of, "$value among $offered")
                val b = assertNotNull(chanceOf(other), "$other among $offered")
                assertTrue(a > b, "$value at $a, $other at $b")
            }
            chance == "below even odds" -> assertTrue(of == null || of < EVEN, "$value at $of of $offered")
            chance == "some" -> assertNotNull(of, "the chance of $value among $offered")
            chance == "none" -> assertTrue(offered.none { named(it, value) }, "$offered")
            else -> error("no chance \"$chance\" of a value offered")
        }
    }

    private fun everyOne(of: Triple<String, String, String>, offered: List<Offered>, chance: String) {
        val now = offered.associate { it.name to it.chance }
        when (chance) {
            "noted" -> noted[of] = now
            "as noted" -> {
                val before = assertNotNull(noted[of], "no chances noted of $of")
                assertEquals(before.keys, now.keys, "the values offered")
                before.forEach { (name, was) ->
                    val again = now.getValue(name)
                    assertTrue(abs((again ?: 0.0) - (was ?: 0.0)) < SAME, "$name at $was before, $again now")
                }
            }
            else -> error("no chance \"$chance\" of every value offered")
        }
    }

    private companion object {
        /** Every value of the field offered: no limit of a page. */
        const val ALL = 10000

        const val EVEN = 0.5
        const val ABOVE = "above "

        /**
         * A chance the same as another within what a refit of the same answers moves: the suggester goes on from the
         * state fitted last a few walks a fit, its scores moving in the third digit (a character the site names 0.989
         * and 0.992 by turns); the penalty climbing a step of ten a refit (#152) moved them by tenths.
         */
        const val SAME = 1e-2
    }
}
