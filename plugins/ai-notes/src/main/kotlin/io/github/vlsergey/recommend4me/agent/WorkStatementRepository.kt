package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT
import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT_VALUE
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Query
import org.jooq.impl.DSL

/**
 * What a reader said a work has, as kept: its field, the group of a statement of the tags, the role of a character in a
 * portion of the work; the item quoted, of a statement with a quote; the values of its field found saying it, and those
 * found ruled out by it.
 */
class StatementRow(
    val id: Long,
    val facet: String,
    val group: String?,
    val role: String?,
    val text: String,
    val quote: String?,
    val item: ItemKey?,
    val part: String?,
    val place: String?,
    val url: String?,
    val reader: String,
    val saidAt: Instant,
    val values: List<String>,
    val rejected: List<Rejection>,
    val proposed: String?,
)

/** A value of a statement's field the statement rules out — the work has it not —, and [why]. */
class Rejection(val value: String, val why: String)

/** Everything the matcher found for one statement, replacing the previous findings. */
class MatchedStatement(
    val id: Long,
    val values: List<String>,
    val rejected: List<Rejection>,
    val proposed: String?,
) {
    init {
        // These columns are in a separate database. Refuse oversized evidence before changing the work's answers.
        val keyLimit = WORK_STATEMENT_VALUE.VALUE.dataType.length()
        require(values.all { it.length <= keyLimit } && rejected.all { it.value.length <= keyLimit }) {
            "Value too long for statement $id"
        }
        require(rejected.all { it.why.length <= WORK_STATEMENT_VALUE.WHY.dataType.length() }) {
            "Reason too long for statement $id"
        }
        require(proposed == null || proposed.length <= WORK_STATEMENT.PROPOSED.dataType.length()) {
            "Proposal too long for statement $id"
        }
    }
}

/** A statement to write: of the work's field [facet], quoting its item when [quote] is given. */
class NewStatement(
    val facet: String,
    val group: String?,
    val role: String?,
    val text: String,
    val quote: String?,
    val part: String?,
    val place: String?,
    val url: String?,
    val reader: String,
)

/**
 * WHAT THE AI READERS SAID THE WORKS HAVE, in the agents' database ([db]) (docs/tagging.md, section 2): of the
 * normalized work, by its number in the dictionaries; the values of its field the matcher found saying each — a tag by
 * its number, a character by its number, a pairing by its two —, moved as the dictionaries merge them
 * ([StatementValues]).
 */
class WorkStatementRepository(private val db: DSLContext) {

    /** The statements of the work [work], as said. A matcher can ask for just the field being changed. */
    fun ofWork(work: Long, facet: String? = null): List<StatementRow> {
        val ofWork = WORK_STATEMENT.WORK.eq(work)
        return read(if (facet == null) ofWork else ofWork.and(WORK_STATEMENT.FACET.eq(facet)))
    }

    /** Only the statements just matched, in the order the matcher sent them. */
    fun matched(work: Long, ids: List<Long>): List<StatementRow> {
        val rows = read(WORK_STATEMENT.WORK.eq(work).and(WORK_STATEMENT.ID.oneOf(ids))).associateBy { it.id }
        return ids.map(rows::getValue)
    }

    /** The statement [id], of the work [work]; none of another work's. */
    fun find(work: Long, id: Long): StatementRow? =
        read(WORK_STATEMENT.ID.eq(id).and(WORK_STATEMENT.WORK.eq(work))).firstOrNull()

    private fun read(where: Condition): List<StatementRow> {
        val s = WORK_STATEMENT
        val rows = db.selectFrom(s).where(where).orderBy(s.SAID_AT, s.ID).fetch()
        if (rows.isEmpty()) return emptyList()
        val t = WORK_STATEMENT_VALUE
        val matched =
            db.select(t.STATEMENT, t.VALUE, t.HAS, t.WHY)
                .from(t)
                .where(t.STATEMENT.oneOf(rows.map { it.id }))
                .orderBy(t.STATEMENT, t.VALUE)
                .fetch()
        val values = matched.filter { it.value3()!! }.groupBy({ it.value1()!! }, { it.value2()!! })
        val rejected =
            matched.filter { !it.value3()!! }.groupBy({ it.value1()!! }, { Rejection(it.value2()!!, it.value4()!!) })
        return rows.map { r ->
            StatementRow(
                r.id!!,
                r.facet!!,
                r.tagGroup,
                r.role,
                r.text!!,
                r.quote,
                r.source?.let { source -> r.item?.let { ItemKey(source, it) } },
                r.part,
                r.place,
                r.url,
                r.reader!!,
                r.saidAt!!,
                values[r.id].orEmpty(),
                rejected[r.id].orEmpty(),
                r.proposed,
            )
        }
    }

    /** The [statements] of the work [work] written, those quoting the item [item]; their ids, in their order. */
    fun add(work: Long, item: ItemKey, statements: List<NewStatement>, now: Instant): List<Long> {
        val s = WORK_STATEMENT
        return statements.map { n ->
            val quoted = n.quote != null
            db.insertInto(s)
                .set(s.WORK, work)
                .set(s.FACET, n.facet)
                .set(s.TAG_GROUP, n.group)
                .set(s.ROLE, n.role)
                .set(s.TEXT, n.text)
                .set(s.QUOTE, n.quote)
                .set(s.SOURCE, item.source.takeIf { quoted })
                .set(s.ITEM, item.id.takeIf { quoted })
                .set(s.PART, n.part)
                .set(s.PLACE, n.place)
                .set(s.URL, n.url)
                .set(s.READER, n.reader)
                .set(s.SAID_AT, now)
                .returningResult(s.ID)
                .fetchOne()!!
                .value1()!!
        }
    }

    /** Replace just these statements' matches and proposals together, including those now naming no values. */
    fun match(matches: List<MatchedStatement>, now: Instant) = db.transaction { c ->
        val tx = DSL.using(c)
        val t = WORK_STATEMENT_VALUE
        val s = WORK_STATEMENT
        tx.deleteFrom(t).where(t.STATEMENT.oneOf(matches.map { it.id })).execute()
        val writes =
            buildList<Query> {
                for (m in matches) {
                    for (value in m.values) {
                        add(tx.insertInto(t, t.STATEMENT, t.VALUE, t.HAS, t.MATCHED_AT).values(m.id, value, true, now))
                    }
                    for (r in m.rejected) {
                        add(
                            tx.insertInto(t, t.STATEMENT, t.VALUE, t.HAS, t.WHY, t.MATCHED_AT)
                                .values(m.id, r.value, false, r.why, now)
                        )
                    }
                    add(tx.update(s).set(s.PROPOSED, m.proposed).where(s.ID.eq(m.id)))
                }
            }
        tx.batch(writes).execute()
    }

    /** The statements [where] tells gone, with the values found saying them. */
    private fun delete(where: Condition) = db.transaction { c ->
        val tx = DSL.using(c)
        val ids = tx.select(WORK_STATEMENT.ID).from(WORK_STATEMENT).where(where).fetch { it.value1()!! }
        if (ids.isNotEmpty()) {
            tx.deleteFrom(WORK_STATEMENT_VALUE).where(WORK_STATEMENT_VALUE.STATEMENT.oneOf(ids)).execute()
            tx.deleteFrom(WORK_STATEMENT).where(WORK_STATEMENT.ID.oneOf(ids)).execute()
        }
    }

    /** The statement [id] gone. */
    fun delete(id: Long) = delete(WORK_STATEMENT.ID.eq(id))

    // --- What a foreign key would do: the works and the values of the dictionaries changed ---

    /** The statements of the work [from] made of [into]. */
    fun workMerged(from: Long, into: Long) {
        db.update(WORK_STATEMENT).set(WORK_STATEMENT.WORK, into).where(WORK_STATEMENT.WORK.eq(from)).execute()
    }

    /** The statements quoting the item [key] made of the work [to]. */
    fun itemTakenOut(key: ItemKey, to: Long) {
        db.update(WORK_STATEMENT).set(WORK_STATEMENT.WORK, to).where(quoting(key)).execute()
    }

    /** The statements quoting the item [key] gone with it, and of the work [work] every one when it is gone too. */
    fun forgotten(key: ItemKey, work: Long, gone: Boolean) {
        delete(if (gone) WORK_STATEMENT.WORK.eq(work).or(quoting(key)) else quoting(key))
    }
}

/** The statements quoting the item [key]. */
private fun quoting(key: ItemKey): Condition = WORK_STATEMENT.SOURCE.eq(key.source).and(WORK_STATEMENT.ITEM.eq(key.id))
