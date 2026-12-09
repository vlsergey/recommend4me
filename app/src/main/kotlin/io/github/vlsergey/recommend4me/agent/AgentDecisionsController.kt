package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.AgentDecisionsApi
import io.github.vlsergey.recommend4me.api.model.AgentDecision
import io.github.vlsergey.recommend4me.api.model.AgentDecisionKind
import io.github.vlsergey.recommend4me.api.model.AgentDecisionPage
import io.github.vlsergey.recommend4me.api.model.AgentReview
import io.github.vlsergey.recommend4me.api.model.DecisionSubject
import io.github.vlsergey.recommend4me.api.model.NewAgentDecision
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * EVERY DECISION THE AI AGENTS MADE BY THE RULES OF THE DICTIONARY (docs/tagging.md, sections 2 and 9): written many at
 * once, a page of them asked by a rule, a tag decided of, a kind, one undone as a later one replaces it. What a
 * decision is of and what it decided are kept as their JSON.
 */
@RestController
class AgentDecisionsController(private val stores: Stores, private val json: JsonMapper) : AgentDecisionsApi {
    private val decisions
        get() = stores.agents.decisions

    override fun listAgentDecisions(
        rule: String?,
        tag: String?,
        kind: AgentDecisionKind?,
        offset: Int,
        limit: Int,
    ): ResponseEntity<AgentDecisionPage> {
        if (tag != null && TagRepository.idOf(tag) == null)
            throw Refusal.NO_SUCH_TAG.refuse(HttpStatus.BAD_REQUEST, "No tag $tag")
        val (total, rows) =
            decisions.page(DecisionFilter(rule, tag, kind?.value), offset.coerceAtLeast(0), limit.coerceIn(1, MAX_PAGE))
        return ResponseEntity.ok(AgentDecisionPage(total, rows.map(::shown)))
    }

    override fun addAgentDecisions(newAgentDecision: List<NewAgentDecision>): ResponseEntity<List<AgentDecision>> {
        val written = newAgentDecision.map {
            NewDecision(
                it.kind.value,
                json.writeValueAsString(it.subject),
                json.writeValueAsString(it.decision),
                it.rule,
                it.ruleVersion,
                it.why,
                it.agent,
                it.reviewed?.value,
                it.reviewer,
            )
        }
        val ids = decisions.add(written, Instant.now())
        return ResponseEntity.ok(ids.map { shown(decisions.find(it)!!) })
    }

    override fun undoAgentDecision(id: Long): ResponseEntity<AgentDecision> {
        decisions.find(id) ?: Refusal.NO_SUCH_NOTE.notFound("No decision $id")
        decisions.undo(id, Instant.now())
        return ResponseEntity.ok(shown(decisions.find(id)!!))
    }

    private fun shown(r: DecisionRow): AgentDecision =
        AgentDecision(
            id = r.id,
            kind = AgentDecisionKind.forValue(r.kind),
            subject = json.readValue(r.subject, DecisionSubject::class.java),
            decision = json.readValue(r.decision, DECISION),
            rule = r.rule,
            ruleVersion = r.ruleVersion,
            agent = r.agent,
            decidedAt = r.decidedAt.atOffset(ZoneOffset.UTC),
            why = r.why,
            reviewed = r.reviewed?.let(AgentReview::forValue),
            reviewer = r.reviewer,
            undoneAt = r.undoneAt?.atOffset(ZoneOffset.UTC),
        )

    private companion object {
        /** The most rows of a page asked for. */
        const val MAX_PAGE = 1000

        /** What a decision decided, as the agent wrote it. */
        val DECISION = object : TypeReference<Map<String, Any?>>() {}
    }
}
