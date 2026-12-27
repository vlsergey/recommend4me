package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_DIGEST
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** The digest of a portion of an item of a work, as kept. */
class DigestRow(
    val id: Long,
    val item: ItemKey,
    val firstPart: String,
    val lastPart: String,
    val text: String,
    val reader: String,
    val saidAt: Instant,
)

/** A digest to write: of the parts from [firstPart] to [lastPart] of an item. */
class NewDigest(val firstPart: String, val lastPart: String, val text: String, val reader: String)

/**
 * THE DIGESTS OF THE PORTIONS OF THE WORKS' ITEMS, in the agents' database ([db]) (docs/tagging.md, section 2): who
 * acts, where, what happens — of the normalized work by its number in the dictionaries, of the item by its own.
 */
class WorkDigestRepository(private val db: DSLContext) {

    /** The digests of the work [work], item by item, as they were written. */
    fun ofWork(work: Long): List<DigestRow> {
        val d = WORK_DIGEST
        return db.selectFrom(d).where(d.WORK.eq(work)).orderBy(d.SOURCE, d.ITEM, d.ID).fetch { r ->
            DigestRow(
                r.id!!,
                ItemKey(r.source!!, r.item!!),
                r.firstPart!!,
                r.lastPart!!,
                r.text!!,
                r.reader!!,
                r.saidAt!!,
            )
        }
    }

    /** The [digests] of the item [item] of the work [work] written; their ids, in their order. */
    fun add(work: Long, item: ItemKey, digests: List<NewDigest>, now: Instant): List<Long> =
        db.transactionResult { config ->
            val tx = DSL.using(config)
            val d = WORK_DIGEST
            digests.map { n ->
                tx.insertInto(d)
                    .set(d.WORK, work)
                    .set(d.SOURCE, item.source)
                    .set(d.ITEM, item.id)
                    .set(d.FIRST_PART, n.firstPart)
                    .set(d.LAST_PART, n.lastPart)
                    .set(d.TEXT, n.text)
                    .set(d.READER, n.reader)
                    .set(d.SAID_AT, now)
                    .returningResult(d.ID)
                    .fetchOne()!!
                    .value1()!!
            }
        }

    /** The digest [id] of the work [work] gone; false of none such. */
    fun delete(work: Long, id: Long): Boolean =
        db.deleteFrom(WORK_DIGEST).where(WORK_DIGEST.ID.eq(id), WORK_DIGEST.WORK.eq(work)).execute() > 0

    // --- What a foreign key would do: the works of the dictionaries changed ---

    /** The digests of the work [from] made of [into]. */
    fun workMerged(from: Long, into: Long) {
        db.update(WORK_DIGEST).set(WORK_DIGEST.WORK, into).where(WORK_DIGEST.WORK.eq(from)).execute()
    }

    /** The digests of the item [key] made of the work [to]. */
    fun itemTakenOut(key: ItemKey, to: Long) {
        db.update(WORK_DIGEST).set(WORK_DIGEST.WORK, to).where(of(key)).execute()
    }

    /** The digests of the item [key] gone with it, and of the work [work] every one when it is gone too. */
    fun forgotten(key: ItemKey, work: Long, gone: Boolean) {
        db.deleteFrom(WORK_DIGEST).where(if (gone) WORK_DIGEST.WORK.eq(work).or(of(key)) else of(key)).execute()
    }

    private fun of(key: ItemKey): Condition = WORK_DIGEST.SOURCE.eq(key.source).and(WORK_DIGEST.ITEM.eq(key.id))
}
