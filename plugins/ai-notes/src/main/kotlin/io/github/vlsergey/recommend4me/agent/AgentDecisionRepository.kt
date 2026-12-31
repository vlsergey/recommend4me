package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.records.AgentDecisionRecord
import io.github.vlsergey.recommend4me.database.agents.tables.references.AGENT_DECISION
import io.github.vlsergey.recommend4me.database.agents.tables.references.STATEMENT_DECISION
import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_FIELD_DECISION
import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.work.FieldCompletion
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

    /** Field decisions belong to the work even if it has no statements. For other decisions ask by their statements. */
    fun ofWork(work: Long): List<DecisionRow> {
        val f = WORK_FIELD_DECISION
        val w = WORK_STATEMENT
        val s = STATEMENT_DECISION
        val fields = db.select(f.DECISION).from(f).where(f.WORK.eq(work)).fetch { it.value1()!! }
        val statements =
            db.select(s.DECISION).from(w).join(s).on(s.STATEMENT.eq(w.ID)).where(w.WORK.eq(work)).fetch {
                it.value1()!!
            }
        return byId(fields + statements, DSL.noCondition())
    }

    /** Replaying a match needs only the still active decisions on the statements in that batch. */
    fun activeOn(statements: Collection<Long>, kind: String): List<DecisionRow> {
        val s = STATEMENT_DECISION
        val d = AGENT_DECISION
        val ids = db.select(s.DECISION).from(s).where(s.STATEMENT.oneOf(statements)).fetch { it.value1()!! }
        return byId(ids, d.KIND.eq(kind).and(d.UNDONE_AT.isNull))
    }

    /** Multiple statements of the same work can name one decision. Return it once, newest first. */
    private fun byId(ids: Collection<Long>, condition: Condition): List<DecisionRow> {
        if (ids.isEmpty()) return emptyList()
        val d = AGENT_DECISION
        return db.selectFrom(d)
            .where(d.ID.oneOf(ids), condition)
            .orderBy(d.DECIDED_AT.desc(), d.ID.desc())
            .fetch(::rowOf)
    }

    /** On a split both works keep the mark. On a merge a shared decision appears once. */
    fun copyFields(from: Long, to: Long) {
        val f = WORK_FIELD_DECISION
        db.selectFrom(f).where(f.WORK.eq(from)).fetch().forEach { row ->
            db.insertInto(f)
                .set(f.WORK, to)
                .set(f.FACET, row.facet)
                .set(f.COMPLETED_AT, row.completedAt)
                .set(f.DECISION, row.decision)
                .onDuplicateKeyIgnore()
                .execute()
        }
    }

    fun forgetFields(work: Long) {
        db.deleteFrom(WORK_FIELD_DECISION).where(WORK_FIELD_DECISION.WORK.eq(work)).execute()
    }

    /** The decision [id]; none of one that is not. */
    fun find(id: Long): DecisionRow? =
        db.selectFrom(AGENT_DECISION).where(AGENT_DECISION.ID.eq(id)).fetchOne()?.let(::rowOf)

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

    /** Commit each decision with all its links. Serialize concurrent retries of the same field mark. */
    @Synchronized
    fun add(decisions: List<NewDecision>, now: Instant): List<Long> = db.transactionResult { config ->
        val tx = DSL.using(config)
        decisions.map { n -> add(tx, n, now) }
    }

    private fun add(tx: DSLContext, n: NewDecision, now: Instant): Long {
        val d = AGENT_DECISION
        val f = WORK_FIELD_DECISION
        val field = n.completed
        if (field != null) {
            tx.select(f.DECISION)
                .from(f)
                .where(f.WORK.eq(field.mark.work), f.FACET.eq(field.facet), f.COMPLETED_AT.eq(field.mark.at))
                .fetchOne()
                ?.value1()
                ?.let {
                    return it
                }
        }
        val id =
            tx.insertInto(d)
                .set(d.KIND, n.kind)
                .set(d.SUBJECT, n.subject)
                .set(d.DECISION, n.decision)
                .set(d.RULE, n.rule)
                .set(d.RULE_VERSION, n.ruleVersion)
                .set(d.WHY, n.why)
                .set(d.AGENT, n.agent)
                .set(d.REVIEWED, n.reviewed)
                .set(d.REVIEWER, n.reviewer)
                .set(d.DECIDED_AT, field?.mark?.at ?: now)
                .returningResult(d.ID)
                .fetchOne()!!
                .value1()!!
        val s = STATEMENT_DECISION
        n.statements.distinct().forEach { statement ->
            tx.insertInto(s).set(s.STATEMENT, statement).set(s.DECISION, id).execute()
        }
        if (field != null) {
            tx.insertInto(f)
                .set(f.WORK, field.mark.work)
                .set(f.FACET, field.facet)
                .set(f.COMPLETED_AT, field.mark.at)
                .set(f.DECISION, id)
                .execute()
        }
        return id
    }

    /** The decision [id] replaced by a later one [now]; one undone already stays as it was. */
    fun undo(id: Long, now: Instant) {
        db.update(AGENT_DECISION)
            .set(AGENT_DECISION.UNDONE_AT, now)
            .where(AGENT_DECISION.ID.eq(id), AGENT_DECISION.UNDONE_AT.isNull)
            .execute()
    }
}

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

/** A subject of a decision naming a tag: its list of tags with the key in it, the key quoted ([String.format]). */
private const val TAGS_NAMING = """"tags":\[[^\]]*"%s""""

class CompletedField(val facet: String, val mark: FieldCompletion)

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
    val completed: CompletedField?,
    val statements: List<Long>,
)
