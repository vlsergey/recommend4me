package io.github.vlsergey.recommend4me.scenario.character

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CharacterMerge
import io.github.vlsergey.recommend4me.character.CharacterRelationsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.json.JsonMapper

/**
 * TWO CHARACTERS MADE ONE, OR TWO AGAIN: the user's merge — what it would do shown first — and parting, as the
 * interface asks them, and an AI agent's, asked over HTTP as the agents ask, the characters named as [CharacterRefs]
 * names them.
 */
class CharacterRelationSteps(
    private val relations: CharacterRelationsController,
    private val stores: Stores,
    private val json: JsonMapper,
    context: WebApplicationContext,
) {
    private val http: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /**
     * What merging the [character] into [main] would do, a row a thing of it: the character it is "shown as", the one
     * "asked, merged already" into it ("none" of the one asked), those "going with it" by commas ("none"), how many
     * "works" were answered on them.
     */
    @Then("merging the character {string} into {string} would show:")
    fun preview(character: String, main: String, rows: DataTable) {
        val p = relations.previewCharacterMerge(stores.characterOf(character), stores.characterOf(main)).body!!
        val shown =
            mapOf(
                "shown as" to p.main.name,
                "asked, merged already" to (p.asked?.name ?: NONE),
                "going with it" to p.carried.joinToString(", ") { it.name }.ifEmpty { NONE },
                "works" to "${p.works}",
            )
        rows.asLists().forEach { (what, value) ->
            assertEquals(value, shown[what] ?: error("no thing \"$what\" of a merge"), "$what of $p")
        }
    }

    /** The user says the [character] is one character with [main], from the universe's screen or a chip's menu. */
    @When("the user merges the character {string} into {string}")
    fun merge(character: String, main: String) {
        relations.mergeCharacter(CharacterMerge(stores.characterOf(character), stores.characterOf(main)))
    }

    /** The user parts the [character] from the one it is merged into. */
    @When("the user parts the character {string} from the one it is merged into")
    fun split(character: String) {
        relations.splitCharacter(stores.characterOf(character))
    }

    /** An AI agent says over HTTP that the [character] is one character with [main]: the main one it answers. */
    @When("an AI agent merges the character {string} into {string} over HTTP, told it is shown as {string}")
    fun agentMerges(character: String, main: String, shown: String) {
        val body = CharacterMerge(stores.characterOf(character), stores.characterOf(main))
        val answer =
            http
                .perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andReturn()
                .response
        assertEquals(OK, answer.status, answer.contentAsString)
        assertEquals(shown, json.readTree(answer.contentAsString).get("name").asString())
    }

    /** An AI agent parts the [character] over HTTP from the one it is merged into. */
    @When("an AI agent parts the character {string} over HTTP")
    fun agentParts(character: String) {
        val answer = http.perform(delete(PATH).param("character", "${stores.characterOf(character)}")).andReturn()
        assertEquals(NO_CONTENT, answer.response.status, answer.response.contentAsString)
    }

    /**
     * Merging the [character] into [main] over HTTP refused: the [main] is it or merged into it — 409, the
     * application's words of it.
     */
    @Then("merging the character {string} into {string} is refused as merging it into itself")
    fun refused(character: String, main: String) {
        val body = CharacterMerge(stores.characterOf(character), stores.characterOf(main))
        val answer =
            http
                .perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andReturn()
                .response
        assertEquals(CONFLICT, answer.status, answer.contentAsString)
        assertEquals(INTO_ITSELF, json.readTree(answer.contentAsString).get("code").asString())
    }

    private companion object {
        const val PATH = "/api/characters/relation"
        const val NONE = "none"
        const val OK = 200
        const val NO_CONTENT = 204
        const val CONFLICT = 409
        const val INTO_ITSELF = "standard:error.characterMergedIntoItself"
    }
}
