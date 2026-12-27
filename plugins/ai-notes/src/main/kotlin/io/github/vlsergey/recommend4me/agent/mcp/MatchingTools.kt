package io.github.vlsergey.recommend4me.agent.mcp

import io.github.vlsergey.recommend4me.agent.AgentDecisionsController
import io.github.vlsergey.recommend4me.agent.AiNotesAutoConfiguration
import io.github.vlsergey.recommend4me.agent.StatementsController
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentDecisionKind
import io.github.vlsergey.recommend4me.api.ainotes.model.DecisionSubject
import io.github.vlsergey.recommend4me.api.ainotes.model.NewAgentDecision
import io.github.vlsergey.recommend4me.api.ainotes.model.NewStatementRejection
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementMatch
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementMatchesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRole
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkStatement
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.work.PluginWorkPages
import io.github.vlsergey.recommend4me.work.ReadingField

/** Agent-only writes, using the same matching and ownership checks as the plugin's REST interface. */
class MatchingTools(
    private val pages: PluginWorkPages,
    private val notes: StatementsController,
    private val log: AgentDecisionsController,
) {
    private fun evidence(key: ItemKey) = notes.listWorkStatements(key.source, key.id).body!!

    fun notedWorks(args: Arguments): Any {
        val limit = args.int("limit", DEFAULT_WORKS)
        val page = notes.notedWorks(args.cursor(), limit + 1)
        val works = page.take(limit)
        val editions = pages.editionsOf(works.map { it.work })
        val rows = works.map { notes ->
            val sites = editions[notes.work].orEmpty().sortedWith(compareBy({ it.source }, { it.id }))
            mapOf(
                "work" to notes.work,
                "editions" to sites.map { mapOf("source" to it.source, "item" to it.id) },
                "statements" to notes.statements,
                "digests" to notes.digests,
            )
        }
        return buildMap<String, Any> {
            put("rows", rows)
            if (page.size > limit) put("next", works.last().work)
        }
    }

    fun statements(args: Arguments): Any {
        val facet = args.optional("facet")
        val rows = evidence(args.item()).filter { facet == null || it.facet == facet }
        return slice(rows, args, args.int("limit", EVIDENCE_SIZE)) { it }
    }

    fun save(args: Arguments): Any {
        val key = args.item()
        val agent = args.text("agent")
        val facts =
            args.entries("facts").map { fact ->
                NewWorkStatement(
                    facet = fact.text("facet"),
                    text = fact.text("text"),
                    reader = agent,
                    group = fact.optional("group"),
                    role = fact.optional("role")?.let(StatementRole::forValue),
                    quote = fact.optional("quote"),
                    part = fact.optional("part"),
                    place = fact.optional("place"),
                )
            }
        val known =
            evidence(key)
                .filter { it.quote == null || (it.source == key.source && it.item == key.id) }
                .associateByTo(mutableMapOf()) {
                    NewWorkStatement(it.facet, it.text, it.reader, it.group, it.role, it.quote, it.part, it.place)
                }
        val fresh = facts.distinct().filter { it !in known }
        checkQuotes(key, fresh)
        if (fresh.isNotEmpty()) {
            val written = notes.addWorkStatements(key.source, key.id, fresh).body!!
            known.putAll(fresh.zip(written))
        }
        return mapOf("ids" to facts.map { known.getValue(it).id }, "created" to fresh.size)
    }

    private fun checkQuotes(key: ItemKey, facts: List<NewWorkStatement>) {
        facts.forEach {
            require(it.group == null || it.facet == "tags") { "Only tag statements have groups" }
            require((it.part == null) == (it.quote == null)) { "Supply part and quote together" }
        }
        facts
            .filter { it.part != null }
            .groupBy { it.part!! }
            .forEach { (part, quotes) ->
                val chapter = pages.chapter(key, part)
                quotes.forEach { require(it.quote!! in chapter) { "Quote missing in part $part for '${it.text}'" } }
            }
    }

    fun match(args: Arguments): Any {
        val key = args.item()
        val agent = args.text("agent")
        val matches =
            args.entries("matches").map { entry ->
                val no = entry.entries("rejected").map { NewStatementRejection(it.text("key"), it.text("why")) }
                require(no.distinctBy { it.key }.size == no.size) { "Repeated rejection" }
                StatementMatch(entry.number("id"), entry.strings("values"), no, entry.optional("proposed"))
            }
        val facet = args.text("facet")
        val ids = evidence(key).filter { it.facet == facet }.map { it.id }.toSet()
        require(matches.all { it.id in ids }) { "Select statements of this work and field" }
        val request = StatementMatchesRequest(agent, matches)
        val saved = notes.matchWorkStatements(key.source, key.id, request).body!!
        val decisions = record(key, saved, agent)
        return mapOf("ids" to saved.map { it.id }, "decisionsWritten" to decisions)
    }

    /** Repeating an interrupted batch can fill missing decisions without repeating the decisions already kept. */
    private fun record(key: ItemKey, saved: List<WorkStatement>, agent: String): Int {
        val kind = AgentDecisionKind.STATEMENT_MATCHED
        val latest =
            log.listWorkDecisions(key.source, key.id)
                .body!!
                .filter { it.kind == kind && it.undoneAt == null }
                .flatMap { d -> d.subject.statements.orEmpty().map { it to d } }
                .asReversed()
                .toMap()
        val decisions = saved.mapNotNull { row ->
            val previous = latest[row.id]
            val outcome =
                mapOf(
                        "values" to row.propertyValues.map { it.key },
                        "rejected" to row.rejected.map { mapOf("key" to it.key, "why" to it.why) },
                        "proposed" to row.proposed,
                    )
                    .filterValues { it != null }
            if (previous?.agent == agent && previous.decision == outcome) null
            else
                NewAgentDecision(
                    kind,
                    DecisionSubject(statements = listOf(row.id)),
                    outcome,
                    "§7.2",
                    "2026-12-17",
                    agent,
                    why = row.text,
                )
        }
        if (decisions.isNotEmpty()) log.addAgentDecisions(decisions)
        return decisions.size
    }

    private fun universeResolved(key: ItemKey, field: ReadingField): Boolean {
        if (field.values.any { it.corrected in ACCEPTED }) return true
        val kind = pages.field(key, UniverseFacets.KIND).values.singleOrNull { it.corrected in ACCEPTED }
        return kind?.key in UniverseFacets.UNIVERSELESS
    }

    fun complete(args: Arguments): Any {
        require(args.flag("readAll")) { "Read the entire work before completing a field" }
        val key = args.item()
        val facet = args.text("facet")
        val agent = args.text("agent")
        val author = AiNotesAutoConfiguration.saidBy(agent)
        val before = pages.field(key, facet)
        if (!before.complete) {
            require(facet != UniverseFacets.UNIVERSE || universeResolved(key, before)) {
                "Confirm a named universe or a kind with no borrowed universe before completing this field"
            }
            pages.complete(key, facet, author)
        }
        val after = if (before.complete) before else pages.field(key, facet)
        val result = mapOf("complete" to after.complete, "completeSaidBy" to after.saidBy)
        if (!after.complete || after.saidBy != author) return result
        val entry =
            NewAgentDecision(
                AgentDecisionKind.FIELD_COMPLETE,
                DecisionSubject(source = key.source, item = key.id, facet = facet),
                mapOf("complete" to true),
                "§2a",
                "2026-12-18",
                agent,
            )
        val decision = log.addAgentDecisions(listOf(entry)).body!!.single()
        return result + ("decisionId" to decision.id)
    }

    private companion object {
        private val ACCEPTED = setOf("ADDED", "CONFIRMED")
        const val EVIDENCE_SIZE = 25
        const val DEFAULT_WORKS = 50
    }
}
