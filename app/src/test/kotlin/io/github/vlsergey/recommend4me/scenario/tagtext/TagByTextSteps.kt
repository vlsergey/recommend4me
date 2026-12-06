package io.github.vlsergey.recommend4me.scenario.tagtext

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AnsweredFacet
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.TagByText
import io.github.vlsergey.recommend4me.api.model.TagByTextAnswer
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.TagVectors
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.tagtext.TagsByTextController
import io.github.vlsergey.recommend4me.tagtext.TextTags
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.util.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.http.ResponseEntity

/**
 * The tags a work's own text says, as their window lists them: each with the place that says it — its best span of the
 * pieces of a chapter, the words of its name marked —; the user's answers on them — yes, not enough, wrong — on the
 * place itself, by the hash of its text; a tag above one the work has, or under one it has not, never asked; the model
 * fitted of the answers of both kinds.
 */
class TagByTextSteps(
    private val stores: Stores,
    private val tagsByText: TagsByTextController,
    private val textTags: TextTags,
    private val corrections: CorrectionsController,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val tags: Tags,
    private val renaming: TagRenaming,
    private val tagVectors: TagVectors,
    private val background: HeldBackground,
) {
    /** The chapters of the work whose tags are found, in order. */
    private var texts = CHAPTERS

    /** The tags as they were answered on last, by their names. */
    private val answered = HashMap<String, TagByText>()

    /** The keys of the tags listed, by their names. */
    private val keys = HashMap<String, String>()

    /** What the last answer made of the facet of tags, for the page to show it at once. */
    private var made: ResponseEntity<List<AnsweredFacet>>? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The tags by the text of the work, their keys noted by their names. */
    private fun list(source: String, work: String) =
        tagsByText.getTagsByText(source, idOf(source, work)).body!!.also { list ->
            list.tags.forEach { keys[it.name] = it.key }
        }

    private fun listed(source: String, work: String, name: String) = list(source, work).tags.single { it.name == name }

    /** The work's chapters, one of each text, saved and made as the background makes them. */
    private fun chapters(source: String, work: String) {
        stores
            .source(source)!!
            .parts
            .save(
                idOf(source, work),
                texts.mapIndexed { i, text -> PartData("c${i + 1}", i, "Chapter ${i + 1}", text, null) },
            )
        background.run()
    }

    /** Chapters enough for the projection of the pieces to be learnt of: of [words] words of no tag's name each. */
    @Given("the work {string} of {string} has {int} chapters of {int} words of no tag's name")
    fun fillers(work: String, source: String, count: Int, words: Int) =
        stores
            .source(source)!!
            .parts
            .save(
                idOf(source, work),
                (1..count).map { k ->
                    val draw = Random(k.toLong())
                    val text = List(words) { FILLER[draw.nextInt(FILLER.size)] }.joinToString(" ")
                    PartData("r$k", k, "Road $k", text, null)
                },
            )

    @Given("the work {string} of {string} has the chapters of the road, of the wyverns and of the galleons")
    fun saga(work: String, source: String) {
        texts = CHAPTERS
        chapters(source, work)
    }

    /** As the background does after the quiet: the list's index, the texts' vectors, the tags counted and encoded. */
    @When("the texts and the tags of {string} are made, as after the quiet")
    fun made(source: String) = inBackground {
        val type = stores.source(source)!!.type
        indexing.writeWaiting(type)
        textVectors.encodeNow(type)
        tags.scope()?.let { renaming.rename(it, it.facet) }
        tagVectors.fill()
    }

    @Then("the tags the text of the work {string} of {string} says are listed, of no model fitted")
    fun listedUnfitted(work: String, source: String) {
        val list = list(source, work)
        assertTrue(!list.pending && !list.fitted && list.tags.isNotEmpty(), "list $list")
    }

    /** The tag quoted of the chapter saying its name, the words of its name marked in the quote. */
    @Then("of the work {string} of {string} its tag {string} is quoted of a chapter, the words {string} marked")
    fun quoted(work: String, source: String, name: String, words: String) {
        val tag = listed(source, work, name)
        val chapter = texts.indexOfFirst { tag.quote in it }
        assertEquals("c${chapter + 1}" to "Chapter ${chapter + 1}", tag.part to tag.partTitle, tag.quote)
        val marked = tag.highlights.map { tag.quote.substring(it.start, it.end) }
        assertEquals(listOf(words), marked.map { it.lowercase() }.distinct(), "marked $marked")
    }

    /** The user's [verdict] — "yes", "not enough", "wrong" — on the place the tag is offered at now. */
    @When("the user answers {string} on the place of the tag {string} of the work {string} of {string}")
    fun answers(verdict: String, name: String, work: String, source: String) {
        val tag = listed(source, work, name)
        answered[name] = tag
        val answer = TagByTextAnswer(tag.key, tag.part, tag.from, tag.to, VERDICTS.getValue(verdict))
        made = tagsByText.answerTagByText(source, idOf(source, work), answer)
    }

    /** Of no yes, nothing made of the facet. */
    @Then("that answer made nothing of the facet")
    fun nothingMade() = assertEquals(200 to emptyList(), made!!.statusCode.value() to made!!.body)

    @Then("that answer is taken") fun taken() = assertEquals(200, made!!.statusCode.value())

    @Then("of the work {string} of {string} its tag {string} is offered of another place")
    fun elsewhere(work: String, source: String, name: String) {
        val again = listed(source, work, name)
        assertTrue(again.quote != answered.getValue(name).quote, "the place answered on offered again: ${again.quote}")
    }

    /** Words put before the place answered on, in its chapter: the place's pieces moved, its text the same. */
    @When("words are put before the place answered on of the tag {string} of the work {string} of {string}")
    fun moved(name: String, work: String, source: String) {
        val quote = answered.getValue(name).quote
        texts = texts.map { if (quote in it) "A new beginning. $it" else it }
        chapters(source, work)
    }

    @Then("of the work {string} of {string} the place answered on of its tag {string} is offered no more")
    fun placeGone(work: String, source: String, name: String) {
        val quote = answered.getValue(name).quote
        assertTrue(list(source, work).tags.none { it.name == name && it.quote == quote }, "${list(source, work)}")
    }

    /** The yes is the user's word on the work's tag, and told the page at once. */
    @Then("the work {string} of {string} is told and kept to have its tag {string}")
    fun yes(work: String, source: String, name: String) {
        val key = keys.getValue(name)
        assertTrue(made!!.body!!.single().answers.any { it.key == key && it.added }, "answered ${made!!.body}")
        assertTrue(
            stores.source(source)!!.corrections.facetsOf(idOf(source, work)).any {
                it.facet == TAGS && it.key == key && it.added
            }
        )
    }

    @Then("the text of the work {string} of {string} offers its tag {string} no more")
    fun notOffered(work: String, source: String, name: String) =
        assertTrue(list(source, work).tags.none { it.name == name }, "${list(source, work)}")

    @Then("the text of the work {string} of {string} offers its tag {string}")
    fun offered(work: String, source: String, name: String) =
        assertTrue(list(source, work).tags.any { it.name == name }, "${list(source, work)}")

    /** The user says the work has the tag by its screen: the page told the tag above it is the work's by it. */
    @When("the user says the work {string} of {string} has the tag {string}, told it has {string} by it")
    fun hasImplying(work: String, source: String, name: String, above: String) {
        val answer = FacetCorrection(facet = TAGS, added = true, key = keys.getValue(name))
        val told = corrections.correctFacet(source, idOf(source, work), answer).body!!
        assertEquals(listOf(keys.getValue(above)), told.facets.single().implied.map { it.key })
    }

    /** The user says the work has not the tag: the page told the tag under it is shown no more. */
    @When("the user says the work {string} of {string} has not the tag {string}, told {string} is shown no more")
    fun hasNotHiding(work: String, source: String, name: String, under: String) {
        val answer = FacetCorrection(facet = TAGS, added = false, key = keys.getValue(name))
        val told = corrections.correctFacet(source, idOf(source, work), answer).body!!
        assertTrue(keys.getValue(under) in told.facets.single().hidden, "hidden $told")
    }

    @When("the user takes back the word on the tag {string} of the work {string} of {string}")
    fun takesBack(name: String, work: String, source: String) {
        corrections.uncorrectFacet(source, idOf(source, work), TAGS, keys.getValue(name))
    }

    @When("the model of the tags by the texts is fitted") fun fitted() = inBackground { textTags.fit() }

    @Then("the tags the text of the work {string} of {string} says are listed by the model, each with its chance")
    fun listedFitted(work: String, source: String) {
        val list = list(source, work)
        assertTrue(list.fitted && list.tags.all { it.chance != null }, "list $list")
    }

    /** An answer on a place there is not: nothing kept. */
    @Then("answering yes on the tag {string} of the work {string} of {string} at a place there is not is refused")
    fun nowhere(name: String, work: String, source: String) =
        assertNotFound(Refusal.NO_SUCH_TAG) {
            val answer = TagByTextAnswer(keys.getValue(name), "c1", NOWHERE, NOWHERE + NOWHERE_LENGTH, YES)
            tagsByText.answerTagByText(source, idOf(source, work), answer)
        }

    private companion object {
        const val TAGS = "tags"

        /** A place no chapter has. */
        const val NOWHERE = 9000
        const val NOWHERE_LENGTH = 8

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

        /** The road, the wyverns, the galleons: the chapters the tags are found in. */
        val CHAPTERS =
            listOf(
                "The road was long, and the travellers walked it for days through the rain and the wind, " +
                    "past villages and farms and forests and the nests of wyverns, " +
                    "their boots wet and their packs heavy, " +
                    "saying little to one another as the miles went by.",
                "Wyverns flew over the castle, wyverns everywhere: the great wyverns of the north circled the " +
                    "towers, breathing fire on the walls, and the little wyverns of the hills followed them, " +
                    "screeching, while the guards hid.",
                "Galleons sailed among the stars, galleons of cosmos with silver hulls, carrying their crews from " +
                    "one star to the next, and the galleons of the fleet kept watch at the edge of the system, " +
                    "waiting for the galleons of the enemy.",
            )
    }
}
