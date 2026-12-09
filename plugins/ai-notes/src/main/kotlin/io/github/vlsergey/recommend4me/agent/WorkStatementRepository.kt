package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT
import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT_VALUE
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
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
 * its number, a character by its value.
 */
class WorkStatementRepository(private val db: DSLContext) {

    /** The statements of the work [work], as said. */
    fun ofWork(work: Long): List<StatementRow> = read(WORK_STATEMENT.WORK.eq(work))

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
                .where(t.STATEMENT.`in`(rows.map { it.id }))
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

    /**
     * The values [values] found saying the statement [id] and those [rejected] found ruled out by it, in place of those
     * before, and the [proposed] one.
     */
    fun match(
        id: Long,
        values: Collection<String>,
        rejected: Collection<Rejection>,
        proposed: String?,
        now: Instant,
    ) = db.transaction { c ->
        val tx = DSL.using(c)
        val t = WORK_STATEMENT_VALUE
        tx.deleteFrom(t).where(t.STATEMENT.eq(id)).execute()
        values.distinct().forEach {
            tx.insertInto(t).set(t.STATEMENT, id).set(t.VALUE, it).set(t.HAS, true).set(t.MATCHED_AT, now).execute()
        }
        rejected
            .distinctBy { it.value }
            .forEach {
                tx.insertInto(t)
                    .set(t.STATEMENT, id)
                    .set(t.VALUE, it.value)
                    .set(t.HAS, false)
                    .set(t.WHY, it.why)
                    .set(t.MATCHED_AT, now)
                    .execute()
            }
        tx.update(WORK_STATEMENT).set(WORK_STATEMENT.PROPOSED, proposed).where(WORK_STATEMENT.ID.eq(id)).execute()
    }

    /** The statements [where] tells gone, with the values found saying them. */
    private fun delete(where: Condition) = db.transaction { c ->
        val tx = DSL.using(c)
        val ids = tx.select(WORK_STATEMENT.ID).from(WORK_STATEMENT).where(where).fetch { it.value1()!! }
        if (ids.isNotEmpty()) {
            tx.deleteFrom(WORK_STATEMENT_VALUE).where(WORK_STATEMENT_VALUE.STATEMENT.`in`(ids)).execute()
            tx.deleteFrom(WORK_STATEMENT).where(WORK_STATEMENT.ID.`in`(ids)).execute()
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

    /**
     * The statements of the field [facet] found said or ruled out by its value [from], merged into [into], said or
     * ruled out by [into]: once of each, as [into] was found.
     */
    fun valueMerged(facet: String, from: String, into: String) = db.transaction { c ->
        val tx = DSL.using(c)
        val t = WORK_STATEMENT_VALUE
        val other = WORK_STATEMENT_VALUE.`as`("other")
        val ofField = DSL.select(WORK_STATEMENT.ID).from(WORK_STATEMENT).where(WORK_STATEMENT.FACET.eq(facet))
        val both = DSL.select(other.STATEMENT).from(other).where(other.VALUE.eq(into))
        tx.deleteFrom(t).where(t.VALUE.eq(from), t.STATEMENT.`in`(both), t.STATEMENT.`in`(ofField)).execute()
        tx.update(t).set(t.VALUE, into).where(t.VALUE.eq(from), t.STATEMENT.`in`(ofField)).execute()
    }
}

/** The statements quoting the item [key]. */
private fun quoting(key: ItemKey): Condition = WORK_STATEMENT.SOURCE.eq(key.source).and(WORK_STATEMENT.ITEM.eq(key.id))
