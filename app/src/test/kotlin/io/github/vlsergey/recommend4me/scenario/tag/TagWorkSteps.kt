package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.TagAnswer
import io.github.vlsergey.recommend4me.api.model.TagValueRef
import io.github.vlsergey.recommend4me.correction.TagAnswersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.correction.AnswerSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The tags of a work as the user answers on them: the user's words kept, the answers refused as the tags stand one
 * under another, what an answer tells the page of the other tags, the tags found to add and the more offered, the tags
 * the expectation of a work is explained by.
 */
class TagWorkSteps(
    private val stores: Stores,
    private val tagAnswers: TagAnswersController,
    private val marking: MarkingController,
    private val search: SearchController,
    private val suggestions: SuggestionsController,
    private val items: ItemsController,
    private val pages: PagesController,
    private val answers: AnswerSteps,
    private val screens: TagScreenSteps,
) {
    /** The key of a tag a row names: "the tag opened", else a site's tag of [source] or "<site>:<tag>". */
    private fun keyOf(source: String, ref: String) =
        if (ref == OPENED) screens.opened ?: error("no screen opened") else stores.tagOf(source, ref)

    /**
     * Every word of the user's on the tags of the work, as its screen shows them: a row a tag — a site's tag,
     * "<site>:<tag>", "the tag opened", "named <its name>" — and the answer, "yes" (added or confirmed) or "no"
     * (crossed out). Every tag shown with the number an answer names it by.
     */
    @Then("the user's words on the tags of the work {string} of {string} are:")
    fun words(work: String, source: String, rows: DataTable) {
        val facets = items.getItemFacets(source, stores.workOf(source, work)).body!!
        val shown = facets.single { it.facet == TAGS }.propertyValues
        fun key(ref: String) =
            ref.removePrefix(NAMED)
                .takeIf { ref.startsWith(NAMED) }
                ?.let { name -> shown.single { it.name.equals(name, ignoreCase = true) }.key } ?: keyOf(source, ref)
        assertEquals(
            rows.asLists().map { (tag, answer) -> key(tag!!) to (answer == "yes") }.toSet(),
            shown.mapNotNull { v -> WORDS[v.corrected]?.let { v.key to it } }.toSet(),
        )
        shown.forEach { assertEquals(TagValueRef(tag = it.key.toLong()), it.ref, "$it") }
    }

    /**
     * The user's answers on the tags refused, a row an answer: the "work", the "tag", the "answer" — "yes" by the field
     * and by the marking alike, "no" by the field — and the words it is "refused" with, "naming" the tag it names.
     */
    @Then("the user's answers on the tags of the works of {string} are refused:")
    fun refused(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val id = stores.workOf(source, row.getValue("work")!!)
            val key = stores.tagOf(source, row.getValue("tag")!!)
            val has = row.getValue("answer") == "yes"
            val refusals = buildList {
                add(
                    assertFailsWith<Refused> {
                        tagAnswers.answerTag(source, id, TagAnswer(added = has, tag = key.toLong()))
                    }
                )
                if (has)
                    add(
                        assertFailsWith<Refused> {
                            marking.answerMarking(MarkAnswer(source, id, TAGS, key, MarkVerdict.YES))
                        }
                    )
            }
            refusals.forEach {
                assertEquals(row.getValue("refused"), it.refusal.code, "$row: ${it.message}")
                row["naming"]?.let { tag -> assertEquals(tag, it.params["tag"]?.lowercase(), "$row") }
            }
        }

    /**
     * What the application answered of the user's answers last, of the other tags of the work, a row a site's tag: "had
     * by it" — a tag above the one answered on, the work has it by the answer —, "shown no more" — under one the work
     * has not. Every tag it tells of is named by its number, the way the interface answers on it and takes it back.
     */
    @Then("the answer on the tags of the work of {string} tells:")
    fun tells(source: String, rows: DataTable) {
        val facet = answers.answered.single().facets.single { it.facet == TAGS }
        (facet.answers.map { it.key to it.ref } + facet.implied.map { it.key to it.ref }).forEach { (key, ref) ->
            assertEquals(TagValueRef(tag = key.toLong()), ref, "$facet")
        }
        rows.asLists().forEach { (tag, told) ->
            val key = stores.tagOf(source, tag!!)
            when (told) {
                "had by it" -> assertEquals(listOf(key), facet.implied.map { it.key }, "$facet")
                "shown no more" -> assertTrue(key in facet.hidden, "$facet")
                else -> error("no word \"$told\" of an answer")
            }
        }
    }

    /**
     * Whether the expectation of the work, as its screen explains it, is moved by the tag of the work: [read] "yes" — a
     * feature of the tag the work has —, or "no".
     */
    @Then("the expectation of the work {string} of {string} is explained by its tag {string}: {word}")
    fun explained(work: String, source: String, name: String, read: String) {
        val feature = "facet:$TAGS:${stores.tagOf(source, name)}"
        val explanation = items.getItemPrediction(source, stores.workOf(source, work)).body!!.explanation
        val features = explanation.flatMap { it.features }
        assertEquals(read == "yes", features.any { it.feature == feature && it.present }, "$explanation")
    }

    /** The more tags the field offers the work ("…") are none of the site's tags [names]. */
    @Then("the more tags of the work {string} of {string} offer none of:")
    fun notOffered(work: String, source: String, names: List<String>) {
        val more =
            suggestions.getCandidates(source, stores.workOf(source, work), TAGS, null, null, null).body!!.map { it.key }
        assertTrue(names.none { stores.tagOf(source, it) in more }, "$more")
    }

    @Then("the more values of the field {string} of the work {string} of {string} are refused: no such field")
    fun noField(facet: String, work: String, source: String) =
        assertNotFound(Refusal.NO_FIELD) {
            suggestions.getCandidates(source, stores.workOf(source, work), facet, null, null, null)
        }

    /**
     * The tags the field of tags of a work of [source] finds to add, a row a search: the text "searched" for ("nothing"
     * of the list of every tag), a site's "tag" of [source] or "<site>:<tag>", and whether it is "found": "yes", "no",
     * "first", "first, once"; the name it is found "named" by.
     */
    @Then("the tags to add to a work of {string} are found so:")
    fun found(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val searched = row.getValue("searched")!!.takeIf { it != "nothing" }
            val found = search.listFacetValues(source, TAGS, searched, if (searched == null) LISTED else FOUND).body!!
            val key = stores.tagOf(source, row.getValue("tag")!!)
            val at = found.indexOfFirst { it.key == key }
            when (row.getValue("found")) {
                "yes" -> assertTrue(at >= 0, "$row: $found")
                "no" -> assertTrue(at < 0, "$row: $found")
                "first" -> assertEquals(0, at, "$row: $found")
                "first, once" -> assertEquals(0 to 1, at to found.count { it.key == key }, "$row: $found")
                else -> error("no answer \"${row["found"]}\" of a tag found")
            }
            row["named"]?.let { assertEquals(it, found[at].name, "$row") }
        }

    /** The page of the work on its site is of no work of the application's. */
    @Then("the site {string} keeps no work {string}")
    fun none(source: String, work: String) =
        assertNull(pages.getPage("https://$source.example/work/$work").body!!.itemId, "$source: $work")

    private companion object {
        /** A tag a row names by its name: "named <its name>". */
        const val NAMED = "named "

        const val TAGS = "tags"

        /** A tag as a row names the one whose screen the user opened. */
        const val OPENED = "the tag opened"

        /** The values found to add. */
        const val FOUND = 10

        /** The values the field lists of nothing searched for. */
        const val LISTED = 500

        /** The user's word on a value, by how its screen marks it: yes, no; none of one the user said nothing of. */
        val WORDS =
            mapOf(
                FacetValueInfo.Corrected.ADDED to true,
                FacetValueInfo.Corrected.CONFIRMED to true,
                FacetValueInfo.Corrected.REMOVED to false,
            )
    }
}
