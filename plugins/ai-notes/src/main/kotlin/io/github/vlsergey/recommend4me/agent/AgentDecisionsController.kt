package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.AgentDecisionsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecision
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecisionKind
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecisionPage
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentReview
import io.github.vlsergey.recommend4me.api.ainotes.model.DecisionSubject
import io.github.vlsergey.recommend4me.api.ainotes.model.NewAgentDecision
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.work.PluginWorks
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * EVERY DECISION THE AI AGENTS MADE BY THE RULES OF THE DICTIONARY (docs/tagging.md, sections 2 and 9): written many at
 * once, a page of them asked by a rule, a tag decided of, a kind, those of a work's statements, one undone as a later
 * one replaces it. What a decision is of and what it decided are kept as their JSON.
 */
class AgentDecisionsController(
    private val notes: AgentNotes,
    private val works: PluginWorks,
    private val tags: PluginTags,
    private val json: JsonMapper,
) : AgentDecisionsApi {
    private val decisions
        get() = notes.decisions

    override fun listAgentDecisions(
        rule: String?,
        tag: String?,
        kind: AgentDecisionKind?,
        offset: Int,
        limit: Int,
    ): ResponseEntity<AgentDecisionPage> {
        // A tag that is not there refused
        tag?.let(tags::idOf)
        val (total, rows) =
            decisions.page(DecisionFilter(rule, tag, kind?.value), offset.coerceAtLeast(0), limit.coerceIn(1, MAX_PAGE))
        return ResponseEntity.ok(AgentDecisionPage(total, rows.map(::shown)))
    }

    override fun listWorkDecisions(source: String, item: Long): ResponseEntity<List<AgentDecision>> {
        val work = works.workOf(ItemKey(source, item))
        return ResponseEntity.ok(decisions.ofWork(work).map(::shown))
    }

    internal fun activeMatches(ids: List<Long>): List<AgentDecision> =
        decisions.activeOn(ids, AgentDecisionKind.STATEMENT_MATCHED.value).map(::shown)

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
                completedField(it),
                it.subject.statements.orEmpty(),
            )
        }
        val ids = decisions.add(written, Instant.now())
        return ResponseEntity.ok(ids.map { shown(decisions.find(it)!!) })
    }

    /** The mark already exists in the dictionaries. The journal can never give an agent credit for the owner's mark. */
    private fun completedField(entry: NewAgentDecision): CompletedField? {
        if (entry.kind != AgentDecisionKind.FIELD_COMPLETE) return null
        val subject = entry.subject
        val item = ItemKey(requireNotNull(subject.source), requireNotNull(subject.item))
        val facet = requireNotNull(subject.facet)
        require(subject.statements.isNullOrEmpty() && subject.tags.isNullOrEmpty() && subject.universe == null) {
            "A completion belongs to a field alone"
        }
        require(entry.decision["complete"] == true && entry.agent.isNotBlank()) {
            "Expected a completed field and agent"
        }
        val mark = requireNotNull(works.completion(item, facet)) { "Field is still open" }
        require(mark.saidBy == AiNotesAutoConfiguration.saidBy(entry.agent)) { "Another author holds this mark" }
        return CompletedField(facet, mark)
    }

    override fun undoAgentDecision(id: Long): ResponseEntity<AgentDecision> {
        decisions.find(id) ?: throw NoSuchElementException("No decision $id")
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
}

/** The most rows of a page asked for. */
private const val MAX_PAGE = 1000

/** What a decision decided, as the agent wrote it. */
private val DECISION = object : TypeReference<Map<String, Any?>>() {}
