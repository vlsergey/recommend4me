package io.github.vlsergey.recommend4me.scenario.marking

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.MarkedWork
import io.github.vlsergey.recommend4me.api.model.MarkingCardsRequest
import io.github.vlsergey.recommend4me.api.model.MarkingItem
import io.github.vlsergey.recommend4me.api.model.MarkingOrder
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.pairing.PairingsController
import io.github.vlsergey.recommend4me.scenario.character.characterKey
import io.github.vlsergey.recommend4me.scenario.character.characterRef
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals

/**
 * THE MARKING OF THE APPLICATION'S VALUES, VALUE BY VALUE: the works to mark by one — a pairing of the dictionary's
 * characters, a tag —, as the index of the list holds them, in every order; their cards read apart; the user's words on
 * them — yes: the pairing the work's, its two characters its main ones; not clear: nothing written, asked no more; no —
 * counted of the pairing, and taken back; the page of a pairing.
 */
class MarkingSteps(
    private val stores: Stores,
    private val marking: MarkingController,
    private val pairings: PairingsController,
) {
    /** The words counted of every pairing as the scenario first read it: yes, no, not clear. */
    private val counted = HashMap<String, List<Int>>()

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * What the page of the pairing told by the key [pairing] — its characters in either order — shows, a row a fact:
     * its "key", its "characters" and the "universes" they are of by their names, whether "in the list of pairings"
     * "the same", the words said on it since the scenario first read it — "yes since", "no since", "not clear since" —,
     * and of all time — its "name", "said of" and "not clear of" so many works, whether "weighed by the models of the
     * sites"; a header "fact | value" or none.
     */
    @Then("the pairing {string} shows:")
    fun pairing(ref: String, rows: DataTable) {
        val made = pairings.getPairing(pairingOf(ref)).body!!
        val counts = listOf(made.yes, made.no, made.unknown)
        val since = counts.zip(counted.getOrPut(made.key) { counts }) { now, then -> "${now - then}" }
        val facts: Map<String, () -> String> =
            mapOf(
                "key" to { stores.characterRef(UniverseFacets.PAIRINGS, made.key) },
                "characters" to { made.characters.map { it.name }.sorted().joinToString(", ") },
                "universes" to { made.universes.sorted().joinToString(", ") },
                "in the list of pairings" to
                    {
                        if (pairings.listPairings().body!!.single { it.key == made.key } == made) "the same"
                        else "other"
                    },
                "yes since" to { since[0] },
                "no since" to { since[1] },
                "not clear since" to { since[2] },
                "name" to { made.name },
                "said of" to { "${made.yes} works" },
                "not clear of" to { "${made.unknown} works" },
                "weighed by the models of the sites" to { if ((made.weight ?: 0.0) > 0.0) "yes" else "no" },
            )
        rows
            .asLists()
            .filter { it != listOf("fact", "value") }
            .forEach { (fact, value) ->
                assertEquals(value, (facts[fact] ?: error("no fact \"$fact\" of a pairing: $made"))(), fact)
            }
    }

    /** The works offered to mark by the pairing — those answered on, or not — in the [order] asked. */
    private fun toMark(pairing: String, answered: Boolean, order: MarkingOrder = MarkingOrder.SCORE) =
        marking.getMarkingWorks(UniverseFacets.PAIRINGS, pairing, answered, order, 0, PAGE).body!!.works

    /**
     * Of the works to mark by the pairing, a row a work of the site and whether it is "listed": "to mark", "answered
     * <yes, no, unclear>", "not listed" — in every order of the works to mark the same.
     */
    @Then("the works of {string} to mark by the pairing {string} are, in every order:")
    fun toMark(source: String, ref: String, rows: DataTable) {
        val pairing = pairingOf(ref)
        val wanted = rows.asMaps().associate { idOf(source, it.getValue("work")!!) to it.getValue("listed")!! }
        val unanswered = toMark(pairing, false).map { it.item }.toSet()
        MarkingOrder.entries.forEach { order ->
            assertEquals(unanswered, toMark(pairing, false, order).map { it.item }.toSet(), "$order")
            val answered = toMark(pairing, true, order).associate { it.item to it.answer }
            val listed =
                wanted.keys.associateWith { id ->
                    answered[id]?.let { "answered ${VERDICTS.getValue(it)}" }
                        ?: if (id in unanswered) "to mark" else "not listed"
                }
            assertEquals(wanted, listed, "$order")
        }
    }

    /**
     * The cards of the works to mark by the value of the field, read apart in the order of the rows, a row a work of
     * the site: its "answer" (none, yes, no, unclear), its "chance" (some, none), its "site's line", the work it is
     * "linked to" ("<work> of <site>"); the columns of the table alone, an empty cell unchecked.
     */
    @Then("the cards to mark by the {word} {string} show the works of {string}:")
    fun cards(facet: String, ref: String, source: String, rows: DataTable) {
        val value = stores.characterKey(facet, ref)
        val wanted = rows.asMaps()
        val ids = wanted.map { idOf(source, it.getValue("work")!!) }
        val read =
            marking.readMarkingCards(MarkingCardsRequest(facet, value, ids.map { MarkingItem(source, it) })).body!!
        assertEquals(ids, read.map { it.item })
        wanted.zip(read).forEach { (row, card) ->
            row.filterValues { !it.isNullOrEmpty() }.forEach { (column, cell) -> assertCard(column!!, cell!!, card) }
        }
    }

    private fun assertCard(column: String, cell: String, card: MarkedWork) {
        val shown =
            when (column) {
                "work" -> cell
                "answer" -> card.answer?.let { VERDICTS.getValue(it) } ?: "none"
                "chance" -> if (card.chance?.let { it in 0.0..1.0 } == true) "some" else "${card.chance}"
                "site's line" -> card.lines.joinToString(", ") { it.line }
                "linked to" ->
                    card.linked.joinToString(", ") { l ->
                        "${stores.source(l.source)!!.items.find(l.item)!!.siteId} of ${l.source}"
                    }
                else -> error("no column \"$column\" of a card")
            }
        assertEquals(cell, shown, "$column of $card")
    }

    /** The user's words on the works of the site by the pairing, a row a work: yes, no, unclear, taken back. */
    @When("the user marks the works of {string} by the pairing {string}:")
    fun marks(source: String, ref: String, rows: DataTable) {
        val pairing = pairingOf(ref)
        rows.asMaps().forEach { row ->
            val id = idOf(source, row.getValue("work")!!)
            when (val answer = row.getValue("answer")) {
                "taken back" -> marking.unanswerMarking(source, id, UniverseFacets.PAIRINGS, pairing)
                else -> {
                    val verdict = VERDICTS.entries.single { it.value == answer }.key
                    marking.answerMarking(MarkAnswer(source, id, UniverseFacets.PAIRINGS, pairing, verdict))
                }
            }
        }
    }

    /** The key of the pairing a scenario names by its two characters ([characterKey]). */
    private fun pairingOf(ref: String) = stores.characterKey(UniverseFacets.PAIRINGS, ref)

    private companion object {
        /** A page holding every work of the scenario to mark. */
        const val PAGE = 50

        val VERDICTS = mapOf(MarkVerdict.YES to "yes", MarkVerdict.NO to "no", MarkVerdict.UNKNOWN to "unclear")
    }
}
