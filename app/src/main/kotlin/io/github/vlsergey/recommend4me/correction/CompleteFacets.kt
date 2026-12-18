package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_COMPLETE
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.FieldCompletion
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE FACETS WHOSE VALUES ARE ALL NAMED: the user's word that a work has no value of a facet but those it has, as the
 * items of one source see it — every item of a work has it alike. Said by the owner or by an AI agent (docs/tagging.md,
 * section 2a): the owner's word makes the mark the owner's, an agent's never touches the owner's.
 */
interface CompleteFacets {
    /** The work, date and author of this particular mark, in one read. */
    fun completion(itemId: Long, facet: String): FieldCompletion?

    /**
     * The word that the work's values of the facet are all named ([complete]), or its taking back, said by [saidBy] —
     * an AI agent by its name, none of the owner. The owner's sets the mark the owner's or takes back any; an agent's
     * sets one where there is none and takes back only an agent's.
     */
    fun setComplete(itemId: Long, facet: String, complete: Boolean, now: Instant, saidBy: String?)

    /**
     * The facets whose values the user said are all named, of each of the items [ids] that has any: by their ids up to
     * a batch of them; of more, every word of the source read once and picked from.
     */
    fun completeOf(ids: Collection<Long>): Map<Long, Set<String>>

    /** The facets whose values the user said are all named, of the item [itemId]. */
    fun completeOf(itemId: Long): Set<String>

    /**
     * The facets whose values are said all named, of the item [itemId], with who said it: an agent's name, null of the
     * owner.
     */
    fun completeSaidBy(itemId: Long): Map<String, String?>

    /** Every item with a facet whose values are all named: they are few, the user says it by hand. */
    fun allComplete(): Map<Long, Set<String>>
}

/** The [CompleteFacets] of the normalized works, in the dictionaries, as the items of the [source] see them. */
internal class WorkCompleteFacets(
    private val db: DSLContext,
    private val source: String,
    private val works: WorkRepository,
) : CompleteFacets {

    override fun completion(itemId: Long, facet: String): FieldCompletion? {
        val c = WORK_FACET_COMPLETE
        return db.select(c.WORK, c.COMPLETED_AT, c.SAID_BY)
            .from(SITE_WORK)
            .join(c)
            .on(c.WORK.eq(SITE_WORK.NORMALIZED))
            .where(SITE_WORK.SOURCE.eq(source), SITE_WORK.ITEM.eq(itemId), c.FACET.eq(facet))
            .fetchOne { FieldCompletion(it.value1()!!, it.value2()!!, it.value3()) }
    }

    override fun setComplete(itemId: Long, facet: String, complete: Boolean, now: Instant, saidBy: String?) {
        val c = WORK_FACET_COMPLETE
        val work = works.of(ItemKey(source, itemId), now)
        val mark = c.WORK.eq(work).and(c.FACET.eq(facet))
        when {
            // An agent takes back an agent's mark alone
            !complete ->
                db.deleteFrom(c).where(mark, if (saidBy == null) DSL.noCondition() else c.SAID_BY.isNotNull).execute()
            // The owner's word makes the mark the owner's
            saidBy == null ->
                db.insertInto(c)
                    .set(c.WORK, work)
                    .set(c.FACET, facet)
                    .set(c.COMPLETED_AT, now)
                    .set(c.SAID_BY, null as String?)
                    .onDuplicateKeyUpdate()
                    .set(c.COMPLETED_AT, now)
                    .set(c.SAID_BY, null as String?)
                    .execute()
            // An agent's word sets a mark where there is none: the owner's stays the owner's
            else ->
                db.insertInto(c)
                    .set(c.WORK, work)
                    .set(c.FACET, facet)
                    .set(c.COMPLETED_AT, now)
                    .set(c.SAID_BY, saidBy)
                    .onDuplicateKeyIgnore()
                    .execute()
        }
    }

    /** The facets whose values are all named, of the source's items that meet the [condition]: item to facets. */
    private fun seenComplete(condition: Condition): Map<Long, Set<String>> {
        val c = WORK_FACET_COMPLETE
        return db.select(SITE_WORK.ITEM, c.FACET)
            .from(SITE_WORK)
            .join(c)
            .on(c.WORK.eq(SITE_WORK.NORMALIZED))
            .where(condition)
            .fetch()
            .groupBy({ it.value1()!! }, { it.value2()!! })
            .mapValues { it.value.toSet() }
    }

    /** By their ids, a [BATCH] of them a query: never every word of the source for many, its every item walked. */
    override fun completeOf(ids: Collection<Long>): Map<Long, Set<String>> =
        ids.distinct().chunked(BATCH).fold(HashMap()) { out, chunk ->
            out.apply { putAll(seenComplete(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, chunk))) }
        }

    override fun completeOf(itemId: Long): Set<String> = completeOf(listOf(itemId))[itemId].orEmpty()

    override fun completeSaidBy(itemId: Long): Map<String, String?> {
        val c = WORK_FACET_COMPLETE
        return db.select(c.FACET, c.SAID_BY)
            .from(SITE_WORK)
            .join(c)
            .on(c.WORK.eq(SITE_WORK.NORMALIZED))
            .where(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, listOf(itemId)))
            .fetch()
            .associate { it.value1()!! to it.value2() }
    }

    override fun allComplete(): Map<Long, Set<String>> = seenComplete(SITE_WORK.SOURCE.eq(source))

    companion object {
        /** The ids a query asks for by their ids at most. */
        private const val BATCH = 1000

        /**
         * The facets the work [from] is said to have all values of named, given to the work [to] as two works are
         * merged: of a facet said so of both, the owner's word stands over an agent's.
         */
        fun give(tx: DSLContext, from: Long, to: Long) {
            val o = WORK_FACET_COMPLETE
            tx.selectFrom(o).where(o.WORK.eq(from)).fetch().forEach {
                val insert =
                    tx.insertInto(o)
                        .set(o.WORK, to)
                        .set(o.FACET, it.facet)
                        .set(o.COMPLETED_AT, it.completedAt)
                        .set(o.SAID_BY, it.saidBy)
                if (it.saidBy == null) insert.onDuplicateKeyUpdate().set(o.SAID_BY, null as String?).execute()
                else insert.onDuplicateKeyIgnore().execute()
            }
        }
    }
}
