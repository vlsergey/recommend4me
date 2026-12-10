package io.github.vlsergey.recommend4me.scenario.tagtext

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagByText
import io.github.vlsergey.recommend4me.api.model.TagByTextAnswer
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tagtext.TagsByTextController
import java.util.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tags a work's own text says, as their window lists them: each with the place that says it — its best span of the
 * pieces of a chapter, the words of its name marked —; the user's answers on them — yes, not enough, wrong — on the
 * place itself, by the hash of its text; the model fitted of the answers of both kinds, in the background.
 */
class TagByTextSteps(
    private val stores: Stores,
    private val siteWorks: SiteWorkSteps,
    private val tagsByText: TagsByTextController,
    private val items: ItemsController,
) {
    /** The tags as they were answered on last, by their names. */
    private val answered = HashMap<String, TagByText>()

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The tags of the window as it showed them last, by their names. */
    private val seen = HashMap<String, TagByText>()

    private fun window(source: String, work: String) =
        tagsByText.getTagsByText(source, idOf(source, work)).body!!.also { w -> w.tags.forEach { seen[it.name] = it } }

    /**
     * Chapters enough for the projection of the pieces to be learnt of: of [words] words of no tag's name each, given
     * by the site's page of them.
     */
    @Given("the work {string} of {string} has {int} chapters of {int} words of no tag's name")
    fun fillers(work: String, source: String, count: Int, words: Int) =
        siteWorks.sendChapters(
            source,
            work,
            (1..count).map { k ->
                val draw = Random(k.toLong())
                val text = List(words) { FILLER[draw.nextInt(FILLER.size)] }.joinToString(" ")
                PartData("r$k", k, "Road $k", text, null)
            },
        )

    /**
     * The window of the tags by the text of the work, made whole, a row a tag of its name, of the columns the table
     * has: the "place" it is quoted at — the title of its chapter or "a chapter", its text the quote's, "listed"
     * anywhere, "another than the one answered on", "not the one answered on", "none" of a tag not listed —, the words
     * of its name "marked" in the quote, its "chance" — "none" of no model fitted, "some" of the model's, every tag
     * listed with one; "the one answered on" of a tag quoted where it was answered on last.
     */
    @Then("the window of the tags by the text of the work {string} of {string} shows:")
    fun shows(work: String, source: String, rows: DataTable) {
        val window = window(source, work)
        assertTrue(!window.pending, "$window")
        rows.asMaps().forEach { row ->
            val name = row.getValue("tag")!!
            val listed = window.tags.filter { it.name == name }
            row["place"]?.let { place(name, it, listed) }
            // A chapter's place quoted of the chapter's own text
            row["place"]
                ?.takeIf { it == A_CHAPTER || it.startsWith("Chapter") }
                ?.let {
                    val tag = listed.single()
                    val text = items.getPart(source, idOf(source, work), tag.part).body!!.content
                    assertTrue(text.contains(tag.quote), "${tag.quote} of $text")
                }
            row["marked"]?.let { marked ->
                val tag = listed.single()
                val words = tag.highlights.map { tag.quote.substring(it.start, it.end).lowercase() }.distinct()
                assertEquals(marked, words.joinToString(", "), tag.quote)
            }
            when (row["chance"]) {
                "none" -> assertTrue(!window.fitted && listed.all { it.chance == null }, "$window")
                "some" -> assertTrue(window.fitted && window.tags.all { it.chance != null }, "$window")
                else -> Unit
            }
        }
    }

    private fun place(name: String, place: String, listed: List<TagByText>) {
        val answeredAt = answered[name]?.quote
        when (place) {
            "none" -> assertEquals(emptyList(), listed)
            "listed",
            A_CHAPTER -> assertEquals(1, listed.size, "$listed")
            "the one answered on" -> assertEquals(answeredAt, listed.single().quote, "$listed")
            "another than the one answered on" -> assertTrue(listed.single().quote != answeredAt, "$listed")
            "not the one answered on" -> assertTrue(listed.none { it.quote == answeredAt }, "$listed")
            else -> assertEquals(place, listed.single().partTitle, "$listed")
        }
    }

    /**
     * The user's answers on the tags of the window, a row a tag by its name, the "answer" on the place it is offered at
     * now — "yes", "not enough", "wrong"; "yes at a place there is not" — and what the page is "told": "nothing" of the
     * facet, "it has it", "refused" of an answer at no place.
     */
    @When("the user answers on the tags by the text of the work {string} of {string}:")
    fun answers(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val name = row.getValue("tag")!!
            val answer = row.getValue("answer")!!
            val window = window(source, work)
            if (answer == NOWHERE_ANSWER) {
                // The tag as the window showed it last: listed now or not
                val tag = seen[name] ?: error("no $name seen")
                assertEquals("refused", row["told"])
                val nowhere = TagByTextAnswer(tag.key, tag.part, NOWHERE, NOWHERE + NOWHERE_LENGTH, YES)
                assertNotFound(Refusal.NO_SUCH_TAG) { tagsByText.answerTagByText(source, idOf(source, work), nowhere) }
                return@forEach
            }
            val tag = window.tags.singleOrNull { it.name == name } ?: error("no $name listed: $window")
            answered[name] = tag
            val given = TagByTextAnswer(tag.key, tag.part, tag.from, tag.to, VERDICTS.getValue(answer))
            val made = tagsByText.answerTagByText(source, idOf(source, work), given)
            assertEquals(OK, made.statusCode.value())
            when (row["told"]) {
                "nothing" -> assertEquals(emptyList(), made.body)
                "it has it" ->
                    assertTrue(made.body!!.single().answers.any { it.key == tag.key && it.added }, "${made.body}")
                else -> Unit
            }
        }

    /**
     * The user's answers on tags at the places the window offers others at, a row a tag by the name of its site's tag,
     * the name of the tag listed "at" whose place it is answered on, and the "answer": the place told answered on for
     * the tag listed.
     */
    @When("the user answers on the tags by the text of the work {string} of {string} at the places of others:")
    fun answersElsewhere(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val at = row.getValue("at")!!
            val window = window(source, work)
            val place = window.tags.singleOrNull { it.name == at } ?: error("no $at listed: $window")
            answered[at] = place
            val given =
                TagByTextAnswer(
                    stores.tagOf(source, row.getValue("tag")!!),
                    place.part,
                    place.from,
                    place.to,
                    VERDICTS.getValue(row.getValue("answer")!!),
                )
            assertEquals(OK, tagsByText.answerTagByText(source, idOf(source, work), given).statusCode.value())
        }

    private companion object {
        const val OK = 200

        /** A place no chapter has. */
        const val NOWHERE = 9000
        const val NOWHERE_LENGTH = 8
        const val NOWHERE_ANSWER = "yes at a place there is not"
        const val A_CHAPTER = "a chapter"

        val YES = TagByTextAnswer.Verdict.YES

        val VERDICTS =
            mapOf(
                "yes" to YES,
                "not enough" to TagByTextAnswer.Verdict.ENOUGH_NOT,
                "wrong" to TagByTextAnswer.Verdict.WRONG,
            )

        /** The words of the chapters of no tag's name. */
        val FILLER =
            "time wind shore fire stones rain boat town bird grass wave night sand moon cloud field river".split(" ")
    }
}
