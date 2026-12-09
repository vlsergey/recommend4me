package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.agent.AgentDecisionsController
import io.github.vlsergey.recommend4me.api.model.AgentDecision
import io.github.vlsergey.recommend4me.api.model.AgentDecisionKind
import io.github.vlsergey.recommend4me.api.model.AgentReview
import io.github.vlsergey.recommend4me.api.model.DecisionSubject
import io.github.vlsergey.recommend4me.api.model.NewAgentDecision
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/**
 * The decisions the AI agents make by the rules of the dictionary (docs/tagging.md): written many at once, a page of
 * them asked by a rule, a tag decided of, a kind, one undone as a later one replaces it.
 */
class AgentDecisionSteps(private val stores: Stores, private val decisions: AgentDecisionsController) {
    /**
     * Decisions made, a row one: its "kind", the site's "tags" of [source] decided of (comma-separated), the "rule" and
     * its "version", "why"; the "verdict" of a reviewer.
     */
    @When("the agents decide of the tags of {string}:")
    fun decide(source: String, rows: DataTable) {
        val made =
            rows.asMaps().map { row ->
                NewAgentDecision(
                    kind = AgentDecisionKind.forValue(row.getValue("kind")!!),
                    subject = DecisionSubject(tags = tagsOf(source, row.getValue("tags")!!)),
                    decision = mapOf("said" to row.getValue("why")!!),
                    rule = row.getValue("rule")!!,
                    ruleVersion = row.getValue("version")!!,
                    agent = AGENT,
                    why = row.getValue("why"),
                    reviewed = row["verdict"]?.takeIf { it.isNotEmpty() }?.let(AgentReview::forValue),
                    reviewer = row["verdict"]?.takeIf { it.isNotEmpty() }?.let { REVIEWER },
                )
            }
        assertEquals(made.map { it.why }, decisions.addAgentDecisions(made).body!!.map { it.why })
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
    fun ofKind(kind: String, rows: DataTable) = check(listed(null, null, AgentDecisionKind.forValue(kind)), rows)

    private fun listed(rule: String?, tag: String?, kind: AgentDecisionKind?): List<AgentDecision> {
        val page = decisions.listAgentDecisions(rule, tag, kind, 0, PAGE).body!!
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
    }
}
