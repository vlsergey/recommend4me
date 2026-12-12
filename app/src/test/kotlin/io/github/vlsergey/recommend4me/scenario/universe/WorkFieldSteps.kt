package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.datatable.DataTableTypeRegistry
import io.cucumber.datatable.DataTableTypeRegistryTableConverter
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.MarkingCardsRequest
import io.github.vlsergey.recommend4me.api.model.MarkingItem
import io.github.vlsergey.recommend4me.api.model.UniverseAnswer
import io.github.vlsergey.recommend4me.correction.UniverseAnswersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.scenario.character.characterRef
import io.github.vlsergey.recommend4me.scenario.character.characterValueOrNull
import io.github.vlsergey.recommend4me.scenario.correction.AnswerSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A FIELD OF A WORK AS ITS SCREEN AND ITS "…" TELL IT, beyond the names and the marks of its values the shared steps
 * read: what is given, shown, offered by "…", drafted, answered, how the values are named — a row a thing and the
 * values it is of, a value by its key, its name, or of the universes as [UniverseSteps] names them. And the user's
 * answers on many works alike, a universe named so too; what the application answered of the last answer.
 */
class WorkFieldSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val candidates: SuggestionsController,
    private val universeAnswers: UniverseAnswersController,
    private val marking: MarkingController,
    private val answerSteps: AnswerSteps,
    private val refs: UniverseSteps,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** A value of a field: its key and its name. */
    class Value(val key: String, val name: String?)

    /** Whether the [token] of a scenario names the value of the [key] and the [name]. */
    fun matches(token: String, key: String, name: String?): Boolean =
        token == key ||
            name?.equals(token, ignoreCase = true) == true ||
            refs.valueOrNull(token) == key ||
            stores.characterValueOrNull(token) == key

    /** The key of a value a scenario names [token]: a universe's, a character's or a pairing's number; else itself. */
    fun keyOf(token: String) = stores.characterValueOrNull(token) ?: refs.valueOrNull(token) ?: token

    /** A key of a value of the [facet] as a scenario names it: a character by its entry, a pairing by its two. */
    fun refOf(facet: String, key: String) = stores.characterRef(facet, key)

    /** The value of the universe the [ref] names, as [UniverseSteps] names it. */
    fun universeOf(ref: String) = refs.valueOf(ref)

    /** The field [facet] of the work — of every field when null — read as needed. */
    inner class Field(val work: String, val source: String, val facet: String?) {
        val id = idOf(source, work)
        val screen by lazy { items.getItem(source, id).body!! }
        val field by lazy { screen.allFacets.find { it.facet == facet } }

        /** The values the screen shows of the field: of every field when it is null. */
        val shown by lazy {
            if (facet == null) screen.allFacets.flatMap { it.propertyValues } else field?.propertyValues.orEmpty()
        }
        val more by lazy { candidates.getCandidates(source, id, facet!!, null, null, null).body!! }

        fun shows(token: String) = shown.any { matches(token, it.key, it.name) }

        fun offers(token: String) = more.any { matches(token, it.key, it.name) }

        fun of(other: String) = Field(work, source, other)

        /** Whether the user said it is not clear the work has the value [token]: its card to mark by it says so. */
        fun unclear(token: String): Boolean {
            val value = keyOf(token)
            val request = MarkingCardsRequest(facet!!, value, listOf(MarkingItem(source, id)))
            return marking.readMarkingCards(request).body!!.single().answer == MarkVerdict.UNKNOWN
        }
    }

    /**
     * The field of the work, a row a thing of it — see [FieldFacts] — and the values it is of, by commas ("none" of
     * none); of the "fields", every field of the work.
     */
    @Then("the work {string} of {string} has of its {word}:")
    fun has(work: String, source: String, facet: String, rows: DataTable) {
        val field = Field(work, source, facet.takeIf { it != FIELDS })
        rows.asLists().drop(1).forEach { (what, values) -> facts.check(field, what!!, values.orEmpty()) }
    }

    private val facts = FieldFacts(this)

    /**
     * The user's answers on every work of the [works] — by commas, "p1..p9" so many — a row an answer as the shared
     * table of the answers takes it ([AnswerSteps]); a universe named as [UniverseSteps] names it answered by its
     * number.
     */
    @When("the user answers on the works {string} of {string}:")
    fun answers(works: String, source: String, rows: DataTable) {
        val header = rows.asLists().first()
        workList(works).forEach { work ->
            rows.asMaps().forEach { row ->
                val universe = row["value"]?.takeIf { row["field"] == UniverseFacets.UNIVERSE }?.let(refs::valueOrNull)
                if (universe != null) answerUniverse(source, work, universe, row.getValue("answer")!!)
                else
                    answerSteps.answers(
                        source,
                        DataTable.create(
                            listOf(listOf("work") + header, listOf(work) + header.map { row[it].orEmpty() }),
                            CONVERTER,
                        ),
                    )
            }
        }
    }

    private fun answerUniverse(source: String, work: String, universe: String, answer: String) {
        val id = idOf(source, work)
        when (answer) {
            "yes",
            "no" ->
                universeAnswers.answerUniverse(
                    source,
                    id,
                    UniverseAnswer(answer == "yes", universe = universe.toLong()),
                )
            "unclear" ->
                marking.answerMarking(MarkAnswer(source, id, UniverseFacets.UNIVERSE, universe, MarkVerdict.UNKNOWN))
            else -> error("no answer \"$answer\" on a universe")
        }
    }

    private fun workList(works: String) =
        works.split(", ").flatMap { one ->
            RANGE.matchEntire(one)?.destructured?.let { (prefix, from, to) ->
                (from.toInt()..to.toInt()).map { "$prefix$it" }
            } ?: listOf(one)
        }

    /**
     * What the application answered of the user's last answer, a row a field it tells the page of — all of them —, the
     * values it "hides" there, those it is "answered on" and "not answered on".
     */
    @Then("the answer tells of the fields:")
    fun answerTells(rows: DataTable) {
        val told = assertNotNull(answerSteps.answered.lastOrNull()).facets.associateBy { it.facet }
        val wanted = rows.asMaps()
        assertEquals(wanted.map { it.getValue("field") }.toSet(), told.keys)
        wanted.forEach { row ->
            val field = told.getValue(row.getValue("field")!!)
            val answered = field.answers.map { it.key }
            assertTrue(listed(row["hides"]).all { keyOf(it) in field.hidden }, "$field")
            assertTrue(listed(row["answered on"]).all { keyOf(it) in answered }, "$field")
            assertTrue(listed(row["not answered on"]).none { keyOf(it) in answered }, "$field")
        }
    }

    private fun listed(values: String?) = values.orEmpty().split(", ").filter { it.isNotEmpty() }

    private companion object {
        const val FIELDS = "fields"
        val RANGE = Regex("(\\D+)(\\d+)\\.\\.\\D*(\\d+)")

        /** The converter of the tables the steps make: of strings alone. */
        val CONVERTER = DataTableTypeRegistryTableConverter(DataTableTypeRegistry(Locale.ENGLISH))
    }
}
