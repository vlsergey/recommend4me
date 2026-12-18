package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecision
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecisionKind
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecisionPage
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentReview
import io.github.vlsergey.recommend4me.api.ainotes.model.DecisionSubject
import io.github.vlsergey.recommend4me.api.ainotes.model.NewAgentDecision
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import org.springframework.http.HttpMethod
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * The decisions the AI agents make by the rules of the dictionary (docs/tagging.md): written many at once, a page of
 * them asked by a rule, a tag decided of, a kind, those of a work's statements, one undone as a later one replaces it —
 * over HTTP, as the agents and the tab of the notes of a work ask the plugin's API.
 */
class AgentDecisionSteps(private val stores: Stores, json: JsonMapper, context: WebApplicationContext) {
    private val ask = AgentsAsk(json, context)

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
        val written = ask.answer(HttpMethod.POST, DECISIONS, LISTED, made)
        assertEquals(made.map { it.why to it.decision }, written.map { it.why to it.decision })
    }

    private fun tagsOf(source: String, names: String): List<String> =
        names.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { stores.tagOf(source, it) }

    /** The decision made for the reason [why] undone: replaced by a later one. */
    @When("the decision {string} is undone")
    fun undo(why: String) {
        val decision = listed(null, null, null).first { it.why == why }
        assertEquals(why, ask.answer(HttpMethod.PUT, "$DECISIONS/${decision.id}/undone", ONE).why)
        ask.assertNotFound(HttpMethod.PUT, "$DECISIONS/${Long.MAX_VALUE}/undone")
    }

    /**
     * A decision of the matcher of the statements [texts] of the work (comma-separated), for the reason [why]: of the
     * statements by their numbers, as the agents write it.
     */
    @When("the agents decide of the statements {string} of the work {string} of {string}: {string}")
    fun decideOfStatements(texts: String, work: String, source: String, why: String) {
        val id = stores.workOf(source, work)
        val asked = texts.split(",").map { it.trim() }
        val statements = ask.answer(HttpMethod.GET, "/items/$source/$id/statements", AgentNoteSteps.STATEMENTS)
        val made =
            NewAgentDecision(
                kind = AgentDecisionKind.STATEMENT_MATCHED,
                subject = DecisionSubject(statements = statements.filter { it.text in asked }.map { it.id }),
                decision = mapOf("said" to why),
                rule = MATCHING,
                ruleVersion = "1",
                agent = AGENT,
                why = why,
            )
        ask.answer(HttpMethod.POST, DECISIONS, LISTED, listOf(made))
    }

    private fun completion(work: String, source: String, field: String, why: String) =
        NewAgentDecision(
            AgentDecisionKind.FIELD_COMPLETE,
            DecisionSubject(source = source, item = stores.workOf(source, work), facet = field),
            mapOf("complete" to true),
            "2a",
            "1",
            AgentNoteSteps.MATCHER,
            why = why,
        )

    @When("the agent logs completion of {string} on {string} of {string} twice for {string}")
    fun complete(field: String, work: String, source: String, why: String) {
        val entry = completion(work, source, field, why)
        fun sent() = ask.answer(HttpMethod.POST, DECISIONS, LISTED, listOf(entry)).single()
        val kept = sent()
        assertEquals(kept.id, sent().id)
        assertEquals(entry.subject, kept.subject)
        assertEquals(entry.decision, kept.decision)
        assertEquals(kept.id, listed(null, null, "fieldComplete").single { it.why == why }.id)
    }

    @Then("the agent cannot log completion of {string} on {string} of {string}")
    fun refused(field: String, work: String, source: String) {
        val entry = completion(work, source, field, "Not the agent's mark")
        ask.assertRefusedAs(HttpMethod.POST, DECISIONS, listOf(entry), BAD_REQUEST, "badRequest")
    }

    /** Decisions on statements and fields are shown together, newest first. */
    @Then("the decisions of the work {string} of {string} are:")
    fun ofWork(work: String, source: String, rows: DataTable) =
        check(ask.answer(HttpMethod.GET, "/items/$source/${stores.workOf(source, work)}/decisions", LISTED), rows)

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
        val params =
            mapOf("offset" to "0", "limit" to "$PAGE", "rule" to rule, "tag" to tag, "kind" to kind)
                .filterValues { it != null }
                .mapValues { it.value!! }
        val page = ask.answer(HttpMethod.GET, DECISIONS, PAGE_OF, params = params)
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
        const val BAD_REQUEST = 400
        const val AGENT = "an agent of the tests"
        const val REVIEWER = "a reviewer of the tests"
        const val PAGE = 1000
        const val DECISIONS = "/decisions"

        /** The rule of matching the statements (docs/tagging.md, section 9). */
        const val MATCHING = "9.4"

        val LISTED = object : TypeReference<List<AgentDecision>>() {}
        val ONE = object : TypeReference<AgentDecision>() {}
        val PAGE_OF = object : TypeReference<AgentDecisionPage>() {}
    }
}
