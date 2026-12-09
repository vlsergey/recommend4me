package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.records.AgentDecisionRecord
import io.github.vlsergey.recommend4me.database.agents.tables.references.AGENT_DECISION
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A decision as kept: what it is of and what it decided as JSON ([DecisionKeys], an object of the agent's). */
class DecisionRow(
    val id: Long,
    val kind: String,
    val subject: String,
    val decision: String,
    val rule: String,
    val ruleVersion: String,
    val why: String?,
    val agent: String,
    val reviewed: String?,
    val reviewer: String?,
    val decidedAt: Instant,
    val undoneAt: Instant?,
)

/** What the decisions are asked by: a rule, a tag decided of (its key), a kind — every one given. */
class DecisionFilter(val rule: String?, val tag: String?, val kind: String?)

/**
 * EVERY DECISION THE AI AGENTS MADE BY THE RULES OF THE DICTIONARY, in the agents' database ([db]) (docs/tagging.md,
 * sections 2 and 9): a page at a time chosen in the database, the newest first.
 */
class AgentDecisionRepository(private val db: DSLContext) {

    /** The page of the decisions the [filter] asks for, from [offset], [limit] at most, and how many there are. */
    fun page(filter: DecisionFilter, offset: Int, limit: Int): Pair<Int, List<DecisionRow>> {
        val d = AGENT_DECISION
        val where = conditionOf(filter)
        val total = db.fetchCount(d, where)
        val rows =
            db.selectFrom(d).where(where).orderBy(d.DECIDED_AT.desc(), d.ID.desc()).offset(offset).limit(limit).fetch {
                rowOf(it)
            }
        return total to rows
    }

    /**
     * The decisions made of any of the statements [ids], the newest first: their subjects naming one of them in their
     * list of statements, asked by a portion of the ids at a time.
     */
    fun ofStatements(ids: Collection<Long>): List<DecisionRow> {
        val d = AGENT_DECISION
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                val naming = STATEMENTS_NAMING.format(chunk.joinToString("|"))
                db.selectFrom(d).where(d.SUBJECT.likeRegex(naming)).fetch { rowOf(it) }
            }
            .distinctBy { it.id }
            .sortedWith(compareByDescending<DecisionRow> { it.decidedAt }.thenByDescending { it.id })
    }

    /** The decision [id]; none of one that is not. */
    fun find(id: Long): DecisionRow? =
        db.selectFrom(AGENT_DECISION).where(AGENT_DECISION.ID.eq(id)).fetchOne()?.let(::rowOf)

    private fun rowOf(r: AgentDecisionRecord) =
        DecisionRow(
            r.id!!,
            r.kind!!,
            r.subject!!,
            r.decision!!,
            r.rule!!,
            r.ruleVersion!!,
            r.why,
            r.agent!!,
            r.reviewed,
            r.reviewer,
            r.decidedAt!!,
            r.undoneAt,
        )

    /**
     * What the [filter] asks for in SQL: of a tag, a subject whose tags name its key — the keys of the tags are
     * numbers, written as strings in the list of the subject's tags ([DecisionKeys]).
     */
    private fun conditionOf(filter: DecisionFilter): Condition {
        val d = AGENT_DECISION
        val rule = filter.rule?.let { d.RULE.eq(it) } ?: DSL.noCondition()
        val kind = filter.kind?.let { d.KIND.eq(it) } ?: DSL.noCondition()
        val tag =
            filter.tag?.let { key -> d.SUBJECT.likeRegex(TAGS_NAMING.format(Regex.escape(key))) } ?: DSL.noCondition()
        return rule.and(kind).and(tag)
    }

    /** The decisions written, in their order: their ids. */
    fun add(decisions: List<NewDecision>, now: Instant): List<Long> {
        val d = AGENT_DECISION
        return decisions.map { n ->
            db.insertInto(d)
                .set(d.KIND, n.kind)
                .set(d.SUBJECT, n.subject)
                .set(d.DECISION, n.decision)
                .set(d.RULE, n.rule)
                .set(d.RULE_VERSION, n.ruleVersion)
                .set(d.WHY, n.why)
                .set(d.AGENT, n.agent)
                .set(d.REVIEWED, n.reviewed)
                .set(d.REVIEWER, n.reviewer)
                .set(d.DECIDED_AT, now)
                .returningResult(d.ID)
                .fetchOne()!!
                .value1()!!
        }
    }

    /** The decision [id] replaced by a later one [now]; one undone already stays as it was. */
    fun undo(id: Long, now: Instant) {
        db.update(AGENT_DECISION)
            .set(AGENT_DECISION.UNDONE_AT, now)
            .where(AGENT_DECISION.ID.eq(id), AGENT_DECISION.UNDONE_AT.isNull)
            .execute()
    }
}

/** A subject of a decision naming a tag: its list of tags with the key in it, the key quoted ([String.format]). */
private const val TAGS_NAMING = """"tags":\[[^\]]*"%s""""

/**
 * A subject of a decision naming one of some statements: its list of statements with one of the numbers, written
 * "1|2|3" ([String.format]), in it as a whole.
 */
private const val STATEMENTS_NAMING = """"statements":\[([^\]]*,)?(%s)[,\]]"""

/** The statements asked by one statement at most: a list of numbers in a query, not a meaning. */
private const val BATCH = 500

/** A decision to write, what it is of and what it decided as JSON. */
class NewDecision(
    val kind: String,
    val subject: String,
    val decision: String,
    val rule: String,
    val ruleVersion: String,
    val why: String?,
    val agent: String,
    val reviewed: String?,
    val reviewer: String?,
)
