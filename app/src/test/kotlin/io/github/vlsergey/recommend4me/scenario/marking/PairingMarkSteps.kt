package io.github.vlsergey.recommend4me.scenario.marking

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.MarkingCardsRequest
import io.github.vlsergey.recommend4me.api.model.MarkingItem
import io.github.vlsergey.recommend4me.api.model.MarkingOrder
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.pairing.PairingsController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The works to mark by a pairing of the dictionary's characters, as the index of the list holds them, their cards read
 * apart; the user's three words on them — yes: the pairing the work's, its two characters its main ones; not clear:
 * nothing written, asked no more; no — counted of the pairing, and taken back.
 */
class PairingMarkSteps(
    private val stores: Stores,
    private val marking: MarkingController,
    private val pairings: PairingsController,
) {
    /** The pairing told last, by its key. */
    private lateinit var pairing: String

    /** The words on it counted as it was told: yes, no, not clear. */
    private lateinit var counted: Triple<Int, Int, Int>

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun idsOf(source: String, works: String) = works.split(", ").map { idOf(source, it) }

    private fun counts() = pairings.getPairing(pairing).body!!.let { Triple(it.yes, it.no, it.unknown) }

    /** The works offered to mark by the pairing — those answered on, or not — in the [order] asked. */
    private fun toMark(answered: Boolean, order: MarkingOrder = MarkingOrder.SCORE) =
        marking.getMarkingWorks(UniverseFacets.PAIRINGS, pairing, answered, order, 0, PAGE).body!!.works

    /** The answers on the [works] of those offered as answered on, in the [order], by the works' numbers. */
    private fun answersOf(source: String, works: String, order: MarkingOrder = MarkingOrder.SCORE) =
        idsOf(source, works).toSet().let { ids ->
            toMark(true, order).filter { it.item in ids }.associate { it.item to it.answer }
        }

    private fun cards(source: String, works: String) =
        marking
            .readMarkingCards(
                MarkingCardsRequest(
                    UniverseFacets.PAIRINGS,
                    pairing,
                    idsOf(source, works).map { MarkingItem(source, it) },
                )
            )
            .body!!

    /** A pairing told by its key alone, its characters in either order: none kept of it. Its words counted. */
    @Then("the pairing of the characters {string} and {string} is told by its key alone, of the characters {string}")
    fun told(a: String, b: String, names: String) {
        val made = pairings.getPairing(UniverseFacets.pairing(b, a)).body!!
        assertEquals(UniverseFacets.pairing(a, b), made.key)
        assertEquals(names.split(", ").toSet(), made.characters.map { it.name }.toSet())
        pairing = made.key
        counted = counts()
    }

    @Then("none of the works {string} of {string} is to mark by that pairing")
    fun noneToMark(works: String, source: String) = assertTrue(toMark(false).none { it.item in idsOf(source, works) })

    @Then("none of the works {string} of {string} is to mark nor answered on by that pairing")
    fun noneAtAll(works: String, source: String) {
        val ids = idsOf(source, works)
        assertTrue(toMark(false).none { it.item in ids } && toMark(true).none { it.item in ids })
    }

    /**
     * The cards of the works asked by their numbers, in the order asked: the last of the site's line, none answered.
     */
    @Then(
        "the cards of the works {string} of {string} by that pairing come in that order, the last of the line " +
            "{string}, answered by none"
    )
    fun cardsRead(works: String, source: String, line: String) {
        val read = cards(source, works)
        assertEquals(idsOf(source, works), read.map { it.item })
        assertEquals(listOf(line), read.last().lines.map { it.line })
        assertTrue(read.all { it.answer == null })
    }

    /** The user's [word] on the work by the pairing: yes, no or unknown. */
    @When("the user answers {word} on the work {string} of {string} by that pairing")
    fun answers(word: String, work: String, source: String) {
        val verdict = MarkVerdict.valueOf(word.uppercase())
        marking.answerMarking(MarkAnswer(source, idOf(source, work), UniverseFacets.PAIRINGS, pairing, verdict))
    }

    @When("the user takes back the answers on the works {string} of {string} by that pairing")
    fun takesBack(works: String, source: String) =
        idsOf(source, works).forEach { marking.unanswerMarking(source, it, UniverseFacets.PAIRINGS, pairing) }

    /** The user's word on the work has the pairing and its [characters] (by commas). */
    @Then("the user said the work {string} of {string} has that pairing and the characters {string}")
    fun said(work: String, source: String, characters: String) {
        val words =
            stores
                .source(source)!!
                .corrections
                .facetsOf(idOf(source, work))
                .filter { it.added }
                .map {
                    it.facet to it.key
                }
        val expected =
            listOf(UniverseFacets.PAIRINGS to pairing) + characters.split(", ").map { UniverseFacets.CHARACTERS to it }
        assertTrue(words.containsAll(expected), "$words")
    }

    @Then("the user said the work {string} of {string} has not that pairing")
    fun saidNot(work: String, source: String) =
        assertEquals(
            listOf(false),
            stores
                .source(source)!!
                .corrections
                .facetsOf(idOf(source, work))
                .filter {
                    it.facet == UniverseFacets.PAIRINGS
                }
                .map { it.added },
        )

    /** Of the [works] answered on, the [answers] (by commas) in their order, by every order of the works to mark. */
    @Then("in every order the works {string} of {string} are answered {string} by that pairing")
    fun answeredInEveryOrder(works: String, source: String, answers: String) {
        val expected = idsOf(source, works).zip(answers.split(", ").map { MarkVerdict.valueOf(it.uppercase()) })
        MarkingOrder.entries.forEach { order ->
            assertEquals(toMark(false).map { it.item }.toSet(), toMark(false, order).map { it.item }.toSet(), "$order")
            assertEquals(expected.toMap(), answersOf(source, works, order), "answered, $order")
        }
    }

    @Then("the cards of the works {string} of {string} by that pairing are answered {string}")
    fun cardsAnswered(works: String, source: String, answers: String) =
        assertEquals(
            answers.split(", ").map { MarkVerdict.valueOf(it.uppercase()) },
            cards(source, works).map { it.answer },
        )

    @Then("the cards of the works {string} of {string} by that pairing tell a chance each")
    fun chances(works: String, source: String) {
        val chances = cards(source, works).map { it.chance }
        assertTrue(chances.all { it != null && it in 0.0..1.0 }, "chances $chances")
    }

    /** Of the words counted as the pairing was told: [yes] more yes, [no] more no, [unknown] more not clear. */
    @Then("that pairing counts {int} yes, {int} no and {int} not clear more")
    fun countsMore(yes: Int, no: Int, unknown: Int) =
        assertEquals(Triple(counted.first + yes, counted.second + no, counted.third + unknown), counts())

    @Then("that pairing is listed among every pairing as it is told alone")
    fun listed() =
        assertEquals(pairings.getPairing(pairing).body, pairings.listPairings().body!!.single { it.key == pairing })

    private companion object {
        /** A page holding every work of the scenario to mark. */
        const val PAGE = 50
    }
}
