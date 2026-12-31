package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentTag
import io.github.vlsergey.recommend4me.api.ainotes.model.NewAgentTag
import io.github.vlsergey.recommend4me.api.model.TagBindingRequest
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagGroupRequest
import io.github.vlsergey.recommend4me.api.model.TagNameRequest
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagCataloguesController
import io.github.vlsergey.recommend4me.tag.TagSortsController
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.springframework.http.HttpMethod
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * The normative tags an AI agent makes (docs/tagging.md, section 2a): made through the plugin's API over HTTP, as the
 * agents make them, and seen on the screen of the tag; a tag made named in a scenario by the name it was made with.
 */
class AgentTagSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val sorts: TagSortsController,
    private val catalogues: TagCataloguesController,
    private val universes: UniverseSteps,
    json: JsonMapper,
    context: WebApplicationContext,
) {
    private val ask = AgentsAsk(json, context)

    /** The tags the agent made in the scenario: name to key. */
    private val made = HashMap<String, String>()

    /** The key of the tag [ref] names: one the agent made by its name, else a site's tag of [source]. */
    fun keyOf(source: String, ref: String): String = made[ref] ?: stores.tagOf(source, ref)

    /**
     * The tags an agent makes, a row a tag: its "name", "group", "universes" by commas, the tags "above" by commas —
     * made before, or sites' tags of [source] —, made in the order of the rows.
     */
    @When("an agent makes the tags of {string}:")
    fun makes(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val name = row.getValue("name")!!
            val tag = ask.answer(HttpMethod.POST, TAGS, MADE, request(source, row))
            assertEquals(name, tag.name, "the tag made")
            assertEquals("ai-notes/${AgentNoteSteps.MATCHER}", tag.saidBy, "the tag made")
            made[name] = tag.key
        }

    /**
     * The tags an agent makes, a row a tag as [makes] takes it, refused each, nothing made: "refused" with the status
     * and the refusal's words ("409 tagNamed").
     */
    @Then("an agent's making the tags of {string} is refused:")
    fun refused(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val (status, code) = row.getValue("refused")!!.split(" ")
            ask.assertRefusedAs(HttpMethod.POST, TAGS, request(source, row), status.toInt(), code)
        }

    private fun request(source: String, row: Map<String?, String?>): NewAgentTag {
        fun listed(column: String) = row[column].orEmpty().split(", ").filter { it.isNotEmpty() }
        return NewAgentTag(
            name = row.getValue("name")!!,
            group = row.getValue("group")!!,
            matcher = AgentNoteSteps.MATCHER,
            universes = listed("universes").map { universes.valueOrNull(it) ?: it },
            above = listed("above").map { keyOf(source, it) },
        )
    }

    /**
     * The tags made as their screens show them, a row a tag: its "name", "group", its "universes" by commas, each "<the
     * universe> by <who said it>", the tags right "above" it by their names, and who "made" it — the agent, or "the
     * user" once the user said a word on it.
     */
    @Then("the tags made are shown:")
    fun shown(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val name = row.getValue("name")!!
            val tag = tags.getTag(made.getValue(name)).body!!
            val said =
                tag.universes.map { u ->
                    val by = if (u.byHand) u.saidBy ?: USER else u.sites.joinToString(", ")
                    "${u.value} by $by"
                }
            val expected =
                row["universes"]
                    .orEmpty()
                    .split(", ")
                    .filter { it.isNotEmpty() }
                    .map {
                        "${universes.valueOf(it.substringBefore(" by "))} by ${it.substringAfter(" by ")}"
                    }
            assertEquals(name, tag.name, "the name of $name")
            assertEquals(row.getValue("group"), tag.group.value, "the group of $name")
            assertEquals(expected.sorted(), said.sorted(), "the universes of $name")
            assertEquals(row["above"].orEmpty(), tag.parents.map { it.name }.sorted().joinToString(", "), "above $name")
            assertEquals(row.getValue("made"), tag.saidBy ?: USER, "who made $name")
        }

    /**
     * The tag made [made] put under the tag [above] — made, or a site's tag of [source] — by the agent, through the
     * application's API as the agents place tags, saying who it is.
     */
    @When("an agent puts the tag made {string} of {string} under {string}")
    fun putsUnder(made: String, source: String, above: String) {
        val by = "ai-notes/${AgentNoteSteps.MATCHER}"
        tags.relateTags(TagRelationRequest(keyOf(source, made), keyOf(source, above), TagRelation.PARENT, by))
    }

    @When("a second agent sorts and renames {string} to {string} and binds and unbinds a catalogue entry")
    fun revise(tag: String, name: String) {
        val key = made.getValue(tag)
        val by = tags.getTag(key).body!!.saidBy
        val group = TagGroupRequest(listOf(key), TagGroupKey.forValue("place"), EDITOR)
        assertEquals(by, sorts.groupTags(group).body!!.single().saidBy)
        assertEquals(by, tags.nameTag(TagNameRequest(key, name, EDITOR)).body!!.saidBy)
        for (bind in listOf(true, false)) {
            val entry = TagEntryRequest(key, "fake", "E1", bind, EDITOR)
            val result = catalogues.bindTagEntry(entry).body!!
            assertEquals(by, result.saidBy)
            assertEquals(bind, result.catalogueEntries.any { it.catalogue == "fake" && it.entry == "E1" })
        }
        made[name] = key
    }

    @When("a second agent moves {string} of {string} to {string} and splits it off as {string}")
    fun split(word: String, source: String, target: String, name: String) {
        val key = made.getValue(target)
        val by = tags.getTag(key).body!!.saidBy
        val bind = TagBindingRequest(source, word, key, EDITOR)
        assertEquals(by, tags.bindSiteTag(bind).body!!.saidBy)
        assertEquals(key, stores.tagOf(source, word))
        val split = tags.bindSiteTag(TagBindingRequest(source, word, saidBy = EDITOR)).body!!
        assertNotEquals(key, split.key)
        assertEquals(EDITOR, split.saidBy)
        assertEquals(split.key, stores.tagOf(source, word))
        assertEquals(EDITOR, tags.nameTag(TagNameRequest(split.key, name, EDITOR)).body!!.saidBy)
        made[name] = split.key
    }

    /** The user names the tag made [made] anew on its screen: [name], the name it is shown by after. */
    @When("the user names the tag made {string} {string}")
    fun names(tag: String, name: String) {
        val key = made.getValue(tag)
        assertEquals(name, tags.nameTag(TagNameRequest(key, name)).body!!.name)
        made[name] = key
    }

    private companion object {
        const val TAGS = "/tags"
        const val EDITOR = "ai-notes/editor-of-tests"
        const val USER = "the user"
        val MADE = object : TypeReference<AgentTag>() {}
    }
}
