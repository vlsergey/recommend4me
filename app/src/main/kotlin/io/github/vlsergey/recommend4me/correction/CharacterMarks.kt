package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_CHARACTER_MARK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * A mark of a character answered on the work of the item [itemId] in the [facet] of the characters: how the [character]
 * is in this work — its sex, its omegaverse role, its age, its being — the normative tag [tag] of the group of the
 * characters; [saidBy] the agent that set it, none of the owner (docs/tagging.md, section 2a). The character by the
 * number of its normalized character.
 */
data class CharacterMark(
    val itemId: Long,
    val facet: String,
    val character: Long,
    val tag: Long,
    val saidBy: String?,
)

/**
 * THE MARKS OF THE CHARACTERS ANSWERED ON THE NORMALIZED WORKS, as the items of the [source] see them — every item of a
 * work has them alike —, each kept beside the answer that the work has the character: the answer is not taken back
 * while a mark stands on it, nor a tag deleted, the database deleting nothing by itself.
 */
class CharacterMarks(private val db: DSLContext, private val source: String, private val works: WorkRepository) {

    /** The mark [tag] of the [character] of the [facet] set on the work of the item [itemId] by [saidBy]. */
    fun set(itemId: Long, facet: String, character: Long, tag: Long, saidBy: String?, now: Instant) {
        val m = WORK_CHARACTER_MARK
        db.insertInto(m)
            .set(m.WORK, works.of(ItemKey(source, itemId), now))
            .set(m.FACET, facet)
            .set(m.VALUE_KEY, character.toString())
            .set(m.TAG, tag)
            .set(m.SAID_BY, saidBy)
            .set(m.MARKED_AT, now)
            .onDuplicateKeyUpdate()
            .set(m.SAID_BY, saidBy)
            .set(m.MARKED_AT, now)
            .execute()
    }

    /** The mark [tag] of the [character] of the [facet] taken from the work of the item [itemId]. */
    fun unset(itemId: Long, facet: String, character: Long, tag: Long) {
        val m = WORK_CHARACTER_MARK
        db.deleteFrom(m)
            .where(
                m.WORK.eq(works.of(ItemKey(source, itemId), Instant.now())),
                m.FACET.eq(facet),
                m.VALUE_KEY.eq(character.toString()),
                m.TAG.eq(tag),
            )
            .execute()
    }

    /** The marks of the work of the item [itemId]. */
    fun of(itemId: Long): List<CharacterMark> = of(listOf(itemId))[itemId].orEmpty()

    /** The marks of the works of the items [ids]: by their ids, a [BATCH] of them a query, as the answers are read. */
    fun of(ids: Collection<Long>): Map<Long, List<CharacterMark>> =
        ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk -> seen(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, chunk)) }
            .groupBy { it.itemId }

    /**
     * The marks of the works of the items [ids] as the models and the card read them: of a character merged into
     * another, the marks of that one ([CharacterMains]) — as its answer is read —, each once.
     */
    fun ofMains(ids: Collection<Long>): Map<Long, List<CharacterMark>> {
        val read = of(ids)
        val mains = CharacterMerging(db).mainsOf(read.values.flatten().map { it.character })
        if (mains.isEmpty()) return read
        return read.mapValues { (_, marks) ->
            marks.map { it.copy(character = mains[it.character] ?: it.character) }.distinct()
        }
    }

    /** The marks [condition] chooses; one of a character of no number — of no answer kept so — skipped. */
    private fun seen(condition: Condition): List<CharacterMark> {
        val m = WORK_CHARACTER_MARK
        return db.select(SITE_WORK.ITEM, m.FACET, m.VALUE_KEY, m.TAG, m.SAID_BY)
            .from(SITE_WORK)
            .join(m)
            .on(m.WORK.eq(SITE_WORK.NORMALIZED))
            .where(condition)
            .orderBy(m.MARKED_AT)
            .fetch()
            .mapNotNull { r ->
                r.value3()!!.toLongOrNull()?.let {
                    CharacterMark(r.value1()!!, r.value2()!!, it, r.value4()!!, r.value5())
                }
            }
    }

    /**
     * The marks of a character on the work of the item [itemId] moved from the facet [from], its answer given on
     * [fromKey] there, to the facet [to], given on [toKey] there: the character said one of the work's main ones from a
     * secondary one, or the other way round; the answer of [to] is there already.
     */
    fun move(itemId: Long, from: String, fromKey: String, to: String, toKey: String) {
        val m = WORK_CHARACTER_MARK
        val work = works.of(ItemKey(source, itemId), Instant.now())
        db.transaction { c ->
            val tx = DSL.using(c)
            tx.selectFrom(m).where(m.WORK.eq(work), m.FACET.eq(from), m.VALUE_KEY.eq(fromKey)).fetch().forEach {
                tx.insertInto(m)
                    .set(m.WORK, work)
                    .set(m.FACET, to)
                    .set(m.VALUE_KEY, toKey)
                    .set(m.TAG, it.tag)
                    .set(m.SAID_BY, it.saidBy)
                    .set(m.MARKED_AT, it.markedAt)
                    .onDuplicateKeyIgnore()
                    .execute()
            }
            dropOf(tx, work, from, fromKey)
        }
    }

    companion object {
        /** The items asked for by their ids a query at most. */
        private const val BATCH = 1000

        /** The marks of the [character] of the [facet] on the [work] gone: its answer is about to go. */
        fun dropOf(tx: DSLContext, work: Long, facet: String, character: String) {
            val m = WORK_CHARACTER_MARK
            tx.deleteFrom(m).where(m.WORK.eq(work), m.FACET.eq(facet), m.VALUE_KEY.eq(character)).execute()
        }

        /** Every mark of the [work] gone: the work is about to go. */
        fun dropOfWork(tx: DSLContext, work: Long) {
            tx.deleteFrom(WORK_CHARACTER_MARK).where(WORK_CHARACTER_MARK.WORK.eq(work)).execute()
        }

        /**
         * The marks of the work [from] given to [to], whose answers it was given already: of a character [to] has by an
         * answer alone — not one it said [to] has not —, a mark [to] has of the same character and tag kept.
         */
        fun give(tx: DSLContext, from: Long, to: Long) {
            val m = WORK_CHARACTER_MARK
            val f = WORK_FACET_CORRECTION
            val has =
                tx.select(f.FACET, f.VALUE_KEY).from(f).where(f.WORK.eq(to), f.ADDED.isTrue).fetchSet {
                    it.value1()!! to it.value2()!!
                }
            tx.selectFrom(m).where(m.WORK.eq(from)).fetch().forEach {
                if ((it.facet!! to it.valueKey!!) !in has) return@forEach
                tx.insertInto(m)
                    .set(m.WORK, to)
                    .set(m.FACET, it.facet)
                    .set(m.VALUE_KEY, it.valueKey)
                    .set(m.TAG, it.tag)
                    .set(m.SAID_BY, it.saidBy)
                    .set(m.MARKED_AT, it.markedAt)
                    .onDuplicateKeyIgnore()
                    .execute()
            }
        }

        /** The marks of the tag [from] made marks of the tag [into] it is merged into: one of both kept once. */
        fun tagMerged(tx: DSLContext, from: Long, into: Long) {
            val m = WORK_CHARACTER_MARK
            tx.selectFrom(m).where(m.TAG.eq(from)).fetch().forEach {
                tx.insertInto(m)
                    .set(m.WORK, it.work)
                    .set(m.FACET, it.facet)
                    .set(m.VALUE_KEY, it.valueKey)
                    .set(m.TAG, into)
                    .set(m.SAID_BY, it.saidBy)
                    .set(m.MARKED_AT, it.markedAt)
                    .onDuplicateKeyIgnore()
                    .execute()
            }
            tx.deleteFrom(m).where(m.TAG.eq(from)).execute()
        }
    }
}
