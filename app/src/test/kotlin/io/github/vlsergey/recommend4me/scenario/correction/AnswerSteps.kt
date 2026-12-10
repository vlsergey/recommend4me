package io.github.vlsergey.recommend4me.scenario.correction

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetAnswer
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.TagAnswer
import io.github.vlsergey.recommend4me.api.model.UniverseAnswer
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.correction.TagAnswersController
import io.github.vlsergey.recommend4me.correction.UniverseAnswersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacets

/**
 * The user's word on the fields of a site's works, as the screen of a work takes it: a row of a table an answer — the
 * work, the field, the value as the user names it, and the answer: "yes", "no", "typed" (its name typed in the field
 * and added as it is), "unclear", "taken back", and of the field itself "all named" and "not all named". A value is, of
 * the tags, the one the site's tag of that name is bound to; else the one of that key or name the work's screen shows;
 * else the one the field's search finds by it. One found nowhere, said "yes", is added by its key when given as one
 * ("pair:a|b"), else by its name. A tag and a universe are answered on and taken back by their numbers, as the screen
 * of a work answers.
 */
class AnswerSteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val tagAnswers: TagAnswersController,
    private val universeAnswers: UniverseAnswersController,
    private val marking: MarkingController,
    private val items: ItemsController,
    private val search: SearchController,
) {
    /** What the application answered of the answers said last: the values they changed. */
    var answered: List<FacetAnswer> = emptyList()
        private set

    @When("the user answers on the works of {string}:")
    fun answers(source: String, rows: DataTable) {
        answered =
            rows.asMaps().mapNotNull { row ->
                val work = row["work"] ?: error("no work: $row")
                val field = row["field"] ?: error("no field: $row")
                answer(source, idOf(source, work), field, row["value"].orEmpty(), row["answer"].orEmpty())
            }
    }

    private fun answer(source: String, id: Long, field: String, value: String, answer: String): FacetAnswer? =
        when (answer) {
            "yes" -> correct(source, id, field, value, true)
            "no" -> correct(source, id, field, value, false)
            // Typed in the field and added as it is, none of the values found picked
            "typed" ->
                when {
                    ofTags(source, field) -> tagAnswers.answerTag(source, id, TagAnswer(added = true, name = value))
                    field == UniverseFacets.UNIVERSE ->
                        universeAnswers.answerUniverse(source, id, UniverseAnswer(added = true, name = value))
                    else -> corrections.correctFacet(source, id, FacetCorrection(field, added = true, name = value))
                }.body!!
            else -> {
                otherwise(source, id, field, value, answer)
                null
            }
        }

    /** An answer that changes no value's place: unclear, taken back, of the field's being named whole. */
    private fun otherwise(source: String, id: Long, field: String, value: String, answer: String) {
        when (answer) {
            "unclear" ->
                marking.answerMarking(
                    MarkAnswer(source, id, field, found(source, id, field, value), MarkVerdict.UNKNOWN)
                )
            "taken back" -> {
                val key = found(source, id, field, value)
                when {
                    ofTags(source, field) -> tagAnswers.unanswerTag(source, id, key.toLong())
                    field == UniverseFacets.UNIVERSE -> universeAnswers.unanswerUniverse(source, id, key.toLong())
                    else -> corrections.uncorrectFacet(source, id, field, key)
                }
            }
            "all named" -> corrections.completeFacet(source, id, field)
            "not all named" -> corrections.uncompleteFacet(source, id, field)
            else -> error("no answer \"$answer\"")
        }
    }

    private fun correct(source: String, id: Long, field: String, value: String, has: Boolean): FacetAnswer {
        val key = keyOf(source, id, field, value)
        check(has || key != null) { "no value \"$value\" of the field $field to say a work has not" }
        return when {
            ofTags(source, field) -> {
                val tag = if (key != null) TagAnswer(added = has, tag = key.toLong()) else TagAnswer(true, name = value)
                tagAnswers.answerTag(source, id, tag)
            }
            field == UniverseFacets.UNIVERSE -> {
                val universe =
                    if (key != null) UniverseAnswer(added = has, universe = key.toLong())
                    else UniverseAnswer(true, name = value)
                universeAnswers.answerUniverse(source, id, universe)
            }
            else -> {
                val correction =
                    when {
                        key != null -> FacetCorrection(field, added = has, key = key)
                        KEYED.matches(value) -> FacetCorrection(field, added = true, key = value)
                        else -> FacetCorrection(field, added = true, name = value)
                    }
                corrections.correctFacet(source, id, correction)
            }
        }.body!!
    }

    private fun found(source: String, id: Long, field: String, value: String) =
        keyOf(source, id, field, value)
            ?: value.takeIf { KEYED.matches(it) }
            ?: error("no value \"$value\" of the field $field")

    private fun keyOf(source: String, id: Long, field: String, value: String): String? {
        if (field == Books.TAGS.key)
            stores.typeOf(source).tags.bindingsOf(source, listOf(value))[value]?.let {
                return TagRepository.key(it)
            }
        // The values the screen shows of the field, a scale's steps among them: (key, name)
        val facet = items.getItem(source, id).body!!.allFacets.find { it.facet == field }
        val shown =
            facet?.propertyValues.orEmpty().map { it.key to it.name } + facet?.steps.orEmpty().map { it.key to it.name }
        // A universe is named by its name in a scenario: its number is the application's
        return shown.firstOrNull { it.first == value }?.first
            ?: shown.firstOrNull { field == UniverseFacets.UNIVERSE && it.second == value }?.first
            ?: shown.firstOrNull { it.second.equals(value, ignoreCase = true) }?.first
            ?: search
                .listFacetValues(source, field, value, SEARCHED)
                .body!!
                .firstOrNull {
                    it.key == value || it.name.equals(value, ignoreCase = true)
                }
                ?.key
    }

    /** Whether the [field] of the [source] is of tags: answered on by a tag's number. */
    private fun ofTags(source: String, field: String) = field in stores.source(source)?.tagFacets.orEmpty()

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private companion object {
        /** The values the field of a value to add lists at most. */
        const val SEARCHED = 10

        /** A value given by a key of its kind ("pair:a|b"), not by a name. */
        val KEYED = Regex("[a-z]+:.+")
    }
}
