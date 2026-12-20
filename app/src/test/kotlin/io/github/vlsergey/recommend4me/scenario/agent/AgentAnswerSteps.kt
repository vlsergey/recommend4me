package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.ainotes.model.CharacterMark as AgentMark
import io.github.vlsergey.recommend4me.api.ainotes.model.CharacterMarksRequest
import io.github.vlsergey.recommend4me.api.model.CharacterMarkRequest
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.scenario.character.characterKey
import io.github.vlsergey.recommend4me.scenario.character.characterOf
import io.github.vlsergey.recommend4me.scenario.character.characterRef
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.springframework.http.HttpMethod
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * Who answered on a work's values and the marks of its characters (docs/tagging.md, section 2a): an AI agent's answers
 * and marks written through the plugin's API over HTTP, as the agents write them; the owner's marks set from the chip
 * of a character on the screen of a work; both read as the screen of the work and the extension on the site's page show
 * them.
 */
class AgentAnswerSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val pages: PagesController,
    private val corrections: CorrectionsController,
    private val universes: UniverseSteps,
    json: JsonMapper,
    context: WebApplicationContext,
) {
    private val ask = AgentsAsk(json, context)

    /**
     * Who answered on the values of the work, a row a value: its "field", the "value" by its key — of the tags a site's
     * tag of [source], of the universes as [UniverseSteps] names them —, "by" whom — "the user", or the agent's name —,
     * and the "answer" when given: "yes" the work has it, "no" it has it not (crossed out), "none" none answered on it,
     * by "nobody"; alike on the screen of the work and on the site's page.
     */
    @Then("the answers on the work {string} of {string} are said by:")
    fun saidBy(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            shown(source, work).forEach { (where, facets) ->
                val field = row.getValue("field")
                val key =
                    row.getValue("value")!!.let {
                        when (field) {
                            TAGS -> stores.tagOf(source, it)
                            UNIVERSE -> universes.valueOf(it)
                            else -> stores.characterKey(field!!, it)
                        }
                    }
                val value = facets.single { it.facet == field }.propertyValues.single { it.key == key }
                val answered = value.corrected != null
                assertEquals(row.getValue("by"), if (answered) value.saidBy ?: USER else NOBODY, "$row on $where")
                row["answer"]?.let { answer ->
                    val shown =
                        when {
                            !answered -> NONE
                            value.corrected == REMOVED -> NO
                            else -> YES
                        }
                    assertEquals(answer, shown, "$row on $where")
                }
            }
        }

    /**
     * The marks of the characters of the work, a row a value of a field of the characters that has any: its "field",
     * the "value" by its key, its "marks" by commas — "<character>: <trait> by <the user or the agent>" —, alike on the
     * screen of the work and on the site's page; a value of the work of no row has none.
     */
    @Then("the marks of the characters of the work {string} of {string} are:")
    fun marks(work: String, source: String, rows: DataTable) {
        val expected =
            rows.asMaps().associate {
                (it.getValue("field")!! to it.getValue("value")!!) to it.getValue("marks")!!.split(", ").sorted()
            }
        shown(source, work).forEach { (where, facets) ->
            val marked =
                facets
                    .filter { it.facet in MARKED }
                    .flatMap { f ->
                        // Of the values the work has: an offer of a pairing shows its members' marks as well
                        f.propertyValues
                            .filter { it.offered != true }
                            .map { value ->
                                if (f.facet == "pairings" && !value.marks.isNullOrEmpty()) {
                                    val members = requireNotNull(value.pairMembers)
                                    assertEquals(value.key, members.joinToString("|") { it.character.toString() })
                                    value.marks.orEmpty().forEach { mark ->
                                        assertEquals(
                                            mark.characterName,
                                            members.single { it.character == mark.character }.name,
                                        )
                                    }
                                }
                                (f.facet to stores.characterRef(f.facet, value.key)) to value.marks.orEmpty()
                            }
                    }
                    .filter { it.second.isNotEmpty() }
                    .associate { (value, marks) ->
                        value to marks.map { "${it.characterName}: ${it.mark} by ${it.saidBy ?: USER}" }.sorted()
                    }
            assertEquals(expected, marked, "the marks on $where")
        }
    }

    /** The work's fields as the screen of the work shows them, then as the extension does on the site's page. */
    /**
     * An agent's word that the work's values of the [field] are all named ("all named") or its taking back ("not all
     * named"), as the agents say it: the owner's mark left as it is.
     */
    @When("an agent says of the work {string} of {string} that its {string} are {string}")
    fun agentCompletes(work: String, source: String, field: String, said: String) {
        val id = stores.workOf(source, work)
        val by = "ai-notes/${AgentNoteSteps.MATCHER}"
        when (said) {
            "all named" -> corrections.completeFacet(source, id, field, by)
            "not all named" -> corrections.uncompleteFacet(source, id, field, by)
            else -> error("no word \"$said\"")
        }
    }

    /**
     * The fields of the work said to have their values all named, a row a field: who said it, "by" — "the user", the
     * agent's name, or "nobody" of a field not said so —, alike on the screen of the work and on the site's page.
     */
    @Then("the fields of the work {string} of {string} named whole are said by:")
    fun completeSaidBy(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            shown(source, work).forEach { (where, facets) ->
                val facet = facets.single { it.facet == row.getValue("field") }
                val by = if (facet.complete == true) facet.completeSaidBy ?: USER else NOBODY
                assertEquals(row.getValue("by"), by, "$row on $where")
            }
        }

    private fun shown(source: String, work: String): List<Pair<String, List<ItemFacet>>> {
        val store = stores.source(source)!!
        val screen = items.getItemFacets(source, stores.workOf(source, work)).body!!
        val page = pages.getPage(store.source.itemUrl(work)).body!!.item!!.facets
        return listOf("the screen" to screen, "the site's page" to page)
    }

    /** An agent's marks of the [character] of the work, by commas: the fixed characteristic codes. */
    @When("an agent marks the character {string} of the work {string} of {string} with the characteristics {string}")
    fun agentMarks(character: String, work: String, source: String, tags: String) {
        val asked = CharacterMarksRequest(stores.characterOf(character), traits(tags), AgentNoteSteps.MATCHER)
        val marked = ask.answer(HttpMethod.PUT, marksOf(source, work), MARKS, asked)
        val agents = marked.filter { it.saidBy != null }.map { it.mark }.toSet()
        assertEquals(asked.marks.toSet(), agents, "the agent's marks")
    }

    /** An agent's marks of the [character] of the work refused, of the refusal [code]. */
    @Then("an agent's marking the character {string} of the work {string} of {string} with {string} is refused: {word}")
    fun agentRefused(character: String, work: String, source: String, tags: String, code: String) =
        ask.assertRefused(
            HttpMethod.PUT,
            marksOf(source, work),
            CharacterMarksRequest(stores.characterOf(character), traits(tags), AgentNoteSteps.MATCHER),
            code,
        )

    /**
     * The user's marks of the characters of the work from their chips, a row a mark: the "field", the character by its
     * key ("value"), the "mark", and whether it is "marked" ("yes") or taken back ("no").
     */
    @When("the user marks the characters of the work {string} of {string}:")
    fun userMarks(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            corrections.markCharacter(source, stores.workOf(source, work), request(row))
        }

    /** The user's marks of the characters of the work refused, a row a mark as [userMarks] takes it, its "refused". */
    @Then("the user's marks of the characters of the work {string} of {string} are refused:")
    fun userRefused(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val refused =
                assertFailsWith<Refused> {
                    corrections.markCharacter(source, stores.workOf(source, work), request(row))
                }
            assertEquals(row.getValue("refused"), refused.refusal.code, "$row: ${refused.message}")
        }

    private fun request(row: Map<String?, String?>) =
        CharacterMarkRequest(
            row.getValue("field")!!,
            stores.characterOf(row.getValue("value")!!),
            row.getValue("mark")!!,
            row.getValue("marked") == "yes",
        )

    private fun traits(tags: String) = tags.split(", ").filter { it.isNotEmpty() && it != NONE }

    private fun marksOf(source: String, work: String) = "/items/$source/${stores.workOf(source, work)}/marks"

    private companion object {
        /** Who answered, of the owner's answers and marks. */
        const val USER = "the user"
        const val NOBODY = "nobody"
        const val NONE = "none"
        const val TAGS = "tags"
        const val UNIVERSE = "universe"
        const val YES = "yes"
        const val NO = "no"
        val REMOVED = FacetValueInfo.Corrected.REMOVED

        /** The fields of the characters, whose values carry marks: a pairing its members'. */
        val MARKED = setOf("characters", "secondary-characters", "pairings")

        val MARKS = object : TypeReference<List<AgentMark>>() {}
    }
}
