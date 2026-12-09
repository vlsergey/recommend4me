package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.agent.AgentDecisionsController
import io.github.vlsergey.recommend4me.api.model.AgentDecision
import io.github.vlsergey.recommend4me.api.model.AgentDecisionKind
import io.github.vlsergey.recommend4me.api.model.AgentDecisionPage
import io.github.vlsergey.recommend4me.api.model.AgentReview
import io.github.vlsergey.recommend4me.api.model.DecisionSubject
import io.github.vlsergey.recommend4me.api.model.NewAgentDecision
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * The decisions the AI agents make by the rules of the dictionary (docs/tagging.md): written many at once, a page of
 * them asked by a rule, a tag decided of, a kind, one undone as a later one replaces it.
 */
class AgentDecisionSteps(
    private val stores: Stores,
    private val decisions: AgentDecisionsController,
    private val json: JsonMapper,
    context: WebApplicationContext,
) {
    /** The application asked over HTTP, as the agents ask it: the JSON they send read as the application reads it. */
    private val agents: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /**
     * Decisions made, a row one: its "kind", the site's "tags" of [source] decided of (comma-separated), the "rule" and
     * its "version", "why"; the "verdict" of a reviewer. What each decided holds a value of none - the universe of a
     * general tag -, kept as it was sent.
     */
    @When("the agents decide of the tags of {string}:")
    fun decide(source: String, rows: DataTable) {
        val made =
            rows.asMaps().map { row ->
                NewAgentDecision(
                    kind = AgentDecisionKind.forValue(row.getValue("kind")!!),
                    subject = DecisionSubject(tags = tagsOf(source, row.getValue("tags")!!)),
                    decision = mapOf("said" to row.getValue("why")!!, "universe" to null),
                    rule = row.getValue("rule")!!,
                    ruleVersion = row.getValue("version")!!,
                    agent = AGENT,
                    why = row.getValue("why"),
                    reviewed = row["verdict"]?.takeIf { it.isNotEmpty() }?.let(AgentReview::forValue),
                    reviewer = row["verdict"]?.takeIf { it.isNotEmpty() }?.let { REVIEWER },
                )
            }
        val sent =
            post("/api/agents/decisions").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(made))
        val answer = agents.perform(sent).andReturn().response
        assertEquals(200, answer.status, answer.contentAsString)
        val written = json.readValue(answer.contentAsString, WRITTEN)
        assertEquals(made.map { it.why to it.decision }, written.map { it.why to it.decision })
    }

    private fun tagsOf(source: String, names: String): List<String> =
        names.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { stores.tagOf(source, it) }

    /** The decision made for the reason [why] undone: replaced by a later one. */
    @When("the decision {string} is undone")
    fun undo(why: String) {
        val decision = listed(null, null, null).first { it.why == why }
        assertEquals(why, decisions.undoAgentDecision(decision.id).body!!.why)
        assertNotFound(Refusal.NO_SUCH_NOTE) { decisions.undoAgentDecision(Long.MAX_VALUE) }
    }

    /** The decisions of the [rule], the newest first, a row one: its "kind", "why", whether "undone". */
    @Then("the decisions of the rule {string} are:")
    fun ofRule(rule: String, rows: DataTable) = check(listed(rule, null, null), rows)

    /** The decisions of the site's tag [tag] of [source], the newest first. */
    @Then("the decisions of the tag {string} of {string} are:")
    fun ofTag(tag: String, source: String, rows: DataTable) = check(listed(null, stores.tagOf(source, tag), null), rows)

    /** The decisions of the [kind], the newest first. */
    @Then("the decisions of the kind {string} are:")
    fun ofKind(kind: String, rows: DataTable) = check(listed(null, null, kind), rows)

    /** A page of the decisions asked over HTTP as the agents ask, every filter by its value of the API. */
    private fun listed(rule: String?, tag: String?, kind: String?): List<AgentDecision> {
        val asked = get("/api/agents/decisions").param("offset", "0").param("limit", "$PAGE")
        rule?.let { asked.param("rule", it) }
        tag?.let { asked.param("tag", it) }
        kind?.let { asked.param("kind", it) }
        val answer = agents.perform(asked).andReturn().response
        assertEquals(200, answer.status, answer.contentAsString)
        val page = json.readValue(answer.contentAsString, AgentDecisionPage::class.java)
        assertEquals(page.total, page.decisions.size, "every decision on one page")
        return page.decisions
    }

    private fun check(listed: List<AgentDecision>, rows: DataTable) {
        val shown = listed.map {
            listOf(
                it.kind.value,
                it.why.orEmpty(),
                if (it.undoneAt != null) "yes" else "no",
                it.reviewed?.value.orEmpty(),
            )
        }
        assertEquals(rows.asLists().drop(1).map { r -> r.map { it.orEmpty() } }, shown)
    }

    private companion object {
        const val AGENT = "an agent of the tests"
        const val REVIEWER = "a reviewer of the tests"
        const val PAGE = 1000

        /** The decisions written, as the application answers them. */
        val WRITTEN = object : TypeReference<List<AgentDecision>>() {}
    }
}
