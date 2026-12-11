package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.records.WorkPairJournalRecord
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_PAIR_JOURNAL
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext

/**
 * Who said a word on a pair: the user by hand, the application — a word "different" taken back, the two works being of
 * one series —, or a model the user had mark the pairs, by its name (owner, 2026-12-03: "in the journal it is to be
 * marked that it was marked not by hand but by the model").
 */
sealed interface SaidBy {
    /** The user, by hand. */
    data object User : SaidBy

    /** The application: a word "different" taken back, the two works being of one series. */
    data object OfSeries : SaidBy

    /** A model the user had mark the pairs, by its [name]. */
    data class Model(val name: String) : SaidBy

    companion object {
        /** Who said a word, as the journal keeps it: taken back of a series, or the name of a model, or the user. */
        fun of(ofSeries: Boolean, model: String?): SaidBy =
            when {
                ofSeries -> OfSeries
                model != null -> Model(model)
                else -> User
            }
    }
}

/**
 * A word of the journal: on the two items as they were pressed, the word said ([answer]; none — the word taken back)
 * and the word the pair had before ([before]; none — no word). [restored]: written of what was kept before the journal
 * was, the word before unknown.
 */
class PairWord(
    val id: Long,
    val saidAt: Instant,
    val first: ItemKey,
    val second: ItemKey,
    val answer: String?,
    val before: String?,
    val restored: Boolean,
    /** Who said it. */
    val by: SaidBy,
) {
    /** A word "different" taken back by the application, the two works being of one series. */
    val ofSeries: Boolean
        get() = by == SaidBy.OfSeries
}

/**
 * The journal of the user's words on two items being one work or not, in the dictionaries: every word said and taken
 * back.
 */
class WorkPairJournal(private val db: DSLContext) {

    /** The word [answer] on the two items, in place of [before], said [by] the user, the application or a model. */
    fun write(a: ItemKey, b: ItemKey, answer: String?, before: String?, now: Instant, by: SaidBy = SaidBy.User) {
        val j = WORK_PAIR_JOURNAL
        db.insertInto(j)
            .set(j.SAID_AT, now)
            .set(j.SOURCE, a.source)
            .set(j.ITEM, a.id)
            .set(j.OTHER_SOURCE, b.source)
            .set(j.OTHER_ITEM, b.id)
            .set(j.ANSWER, answer)
            .set(j.ANSWER_BEFORE, before)
            .set(j.OF_SERIES, by == SaidBy.OfSeries)
            .set(j.SAID_BY, (by as? SaidBy.Model)?.name)
            .execute()
    }

    /** A page of the words on two items of the [sources], the newest first: [limit] of them from [offset]. */
    fun page(sources: Collection<String>, offset: Int, limit: Int): List<PairWord> {
        val j = WORK_PAIR_JOURNAL
        return db.selectFrom(j)
            .where(ofSources(sources))
            .orderBy(j.SAID_AT.desc(), j.ID.desc())
            .offset(offset)
            .limit(limit)
            .fetch(::wordOf)
    }

    /** How many words on two items of the [sources] there are: counted in the database. */
    fun count(sources: Collection<String>): Int = db.fetchCount(WORK_PAIR_JOURNAL, ofSources(sources))

    /** The word [id], by its key; null of none. */
    fun word(id: Long): PairWord? =
        db.selectFrom(WORK_PAIR_JOURNAL).where(WORK_PAIR_JOURNAL.ID.eq(id)).fetchOne()?.let(::wordOf)

    /**
     * Of the [words], those that are the newest on their pair — of the two items either way: the words on those pairs
     * alone read, by the index of the pairs.
     */
    fun newestAmong(words: Collection<PairWord>): Set<Long> {
        val j = WORK_PAIR_JOURNAL
        val pairs = words.map { pairOf(it.first, it.second) }.distinct()
        val newest = HashMap<Pair<ItemKey, ItemKey>, Pair<Instant, Long>>()
        val wanted = pairs.toSet()
        // The words of the pairs' items as the first of a word — either way, so of every item of the pairs — by the
        // index of the pairs, the items joined to it ([AskedKeys]): H2 walks the whole table for a chain of "or", and
        // every word of the source for a list of items. The pairs picked
        pairs
            .flatMap { it.toList() }
            .distinct()
            .groupBy({ it.source }, { it.id })
            .forEach { (source, items) ->
                items.chunked(BATCH).forEach { chunk ->
                    val asked = AskedKeys.numbers(chunk)
                    db.select(j.ID, j.SAID_AT, j.SOURCE, j.ITEM, j.OTHER_SOURCE, j.OTHER_ITEM)
                        .from(asked.table)
                        .join(j)
                        .on(j.SOURCE.eq(source), j.ITEM.eq(asked.key))
                        .fetch { r ->
                            val pair = pairOf(ItemKey(r.value3()!!, r.value4()!!), ItemKey(r.value5()!!, r.value6()!!))
                            if (pair in wanted) {
                                val at = r.value2()!! to r.value1()!!
                                newest.merge(pair, at) { x, y -> maxOf(x, y, compareBy({ it.first }, { it.second })) }
                            }
                        }
                }
            }
        return words.filter { newest[pairOf(it.first, it.second)]?.second == it.id }.mapTo(HashSet()) { it.id }
    }

    private fun ofSources(sources: Collection<String>): Condition =
        WORK_PAIR_JOURNAL.SOURCE.oneOf(sources).and(WORK_PAIR_JOURNAL.OTHER_SOURCE.oneOf(sources))

    private fun wordOf(r: WorkPairJournalRecord) =
        PairWord(
            r.id!!,
            r.saidAt!!,
            ItemKey(r.source!!, r.item!!),
            ItemKey(r.otherSource!!, r.otherItem!!),
            r.answer,
            r.answerBefore,
            r.restored!!,
            SaidBy.of(r.ofSeries!!, r.saidBy),
        )

    private companion object {
        /** The pairs asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 200

        /** The two items in the order a pair is kept in, the smaller key first. */
        fun pairOf(a: ItemKey, b: ItemKey): Pair<ItemKey, ItemKey> = if (a.toString() < b.toString()) a to b else b to a
    }
}
