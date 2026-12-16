package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.ainotes.model.DictionaryNote
import io.github.vlsergey.recommend4me.api.ainotes.model.NewDictionaryNote
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import kotlin.test.assertEquals
import org.springframework.http.HttpMethod
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * What the AI agents keep in mind of the tags and the universes, asked as an agent asks it: a note written of a tag or
 * of a universe, read by the ones asked, deleted.
 */
class DictionaryNoteSteps(
    private val made: AgentTagSteps,
    private val universes: UniverseSteps,
    json: JsonMapper,
    context: WebApplicationContext,
) {
    private val ask = AgentsAsk(json, context)

    /**
     * The notes an agent writes, a row a note: the site's "tag" of [source] or the "universe" it is of, its "text" —
     * sent at once.
     */
    @When("an agent notes of the dictionary of {string}:")
    fun notes(source: String, rows: DataTable) {
        val written = rows.asMaps().map { note(source, it) }
        val answered = ask.answer(HttpMethod.POST, NOTES, LISTED, written)
        assertEquals(written.map { it.text }, answered.map { it.text }, "the notes written, in the order sent")
    }

    /** A note of a row of both a "tag" of [source] and a "universe", or of neither, refused, nothing written. */
    @Then("an agent's noting of the dictionary of {string} is refused:")
    fun refused(source: String, rows: DataTable) {
        rows.asMaps().forEach { ask.assertRefusedAs(HttpMethod.POST, NOTES, listOf(note(source, it)), BAD, BAD_CODE) }
    }

    /** The note [text] of the site's tag [tag] of [source] gone. */
    @When("the note {string} of the tag {string} of {string} is deleted")
    fun deletes(text: String, tag: String, source: String) {
        val note = listed(mapOf("tag" to made.keyOf(source, tag))).first { it.text == text }.id
        ask.answer(HttpMethod.DELETE, "$NOTES/$note", LISTED)
        ask.assertNotFound(HttpMethod.DELETE, "$NOTES/$note")
    }

    /**
     * The notes of the site's tag [tag] of [source] and of the universe [universe], asked at once, in their order: a
     * row a note, its tag's name or "the universe" asked ("of") and its "text".
     */
    @Then("the notes of the tag {string} of {string} and of the universe {string} are:")
    fun notesAre(tag: String, source: String, universe: String, rows: DataTable) {
        val asked = universes.valueOf(universe)
        val shown =
            listed(mapOf("tag" to made.keyOf(source, tag), "universe" to asked)).map {
                listOf(it.tag?.name ?: if (it.universe == asked) THE_UNIVERSE else it.universe!!, it.text)
            }
        assertEquals(rows.asLists().drop(1), shown)
    }

    private fun listed(params: Map<String, String>): List<DictionaryNote> =
        ask.answer(HttpMethod.GET, NOTES, LISTED, params = params)

    private fun note(source: String, row: Map<String?, String?>): NewDictionaryNote =
        NewDictionaryNote(
            text = row["text"].orEmpty(),
            agent = AGENT,
            tag = row["tag"]?.takeIf { it.isNotEmpty() }?.let { made.keyOf(source, it) },
            universe = row["universe"]?.takeIf { it.isNotEmpty() }?.let(universes::valueOf),
            source = "https://canon.example/${row["text"].orEmpty()}",
        )

    private companion object {
        const val NOTES = "/notes"
        const val AGENT = "an agent of the tests"
        const val BAD = 400
        const val BAD_CODE = "badRequest"
        const val THE_UNIVERSE = "the universe"
        val LISTED = object : TypeReference<List<DictionaryNote>>() {}
    }
}
