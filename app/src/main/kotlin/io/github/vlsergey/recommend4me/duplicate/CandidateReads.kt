package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.duplicates.tables.references.DUPLICATE_CANDIDATE
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(CandidateReads::class.java)

/**
 * THE CANDIDATES OF THE LAST SEARCH READ: by their keys, by the keys of their works, the answered ones, or every one
 * streamed to a computation — never every one held as objects (owner, 2026-11-20). The few names of the sources and of
 * the facets' families one string each, not a copy a pair.
 */
class CandidateReads internal constructor(private val db: DSLContext) {

    /**
     * Every candidate, streamed to [action] one by one, none held: what a computation over every pair reads (owner,
     * 2026-11-20: no repository gives every row of a table as objects — two and a half million pairs read whole for a
     * request took 4 GB, and six such requests the whole memory).
     */
    fun forEach(reads: WholeReads, action: (DuplicateCandidate) -> Unit) =
        reads.reading("every pair of the duplicates") {
            val progress = LoggedProgress(log, "the pairs of works read", db.fetchCount(DUPLICATE_CANDIDATE).toLong())
            stream(DSL.noCondition()) {
                action(it)
                progress.advance()
            }
            progress.endedIfLong()
        }

    /**
     * Of every pair not answered, its two works and its chance of one work as kept with it ([PairScore]), streamed:
     * nothing else of it read — what the search of the authors' duplicates weighs their works by.
     */
    fun forEachChance(action: (ItemKey, ItemKey, Double) -> Unit) {
        val c = DUPLICATE_CANDIDATE
        val names = HashMap<String, String>()
        val progress =
            LoggedProgress(log, "the pairs of works not answered read", db.fetchCount(c, c.ANSWER.isNull).toLong())
        db.select(c.SOURCE, c.ITEM_ID, c.OTHER_SOURCE, c.OTHER_ITEM_ID, c.SAME_CHANCE)
            .from(c)
            .where(c.ANSWER.isNull)
            .fetchSize(FETCH)
            .fetchLazy()
            .use { cursor ->
                cursor.forEach { r ->
                    action(
                        ItemKey(names.getOrPut(r.value1()!!) { r.value1()!! }, r.value2()!!),
                        ItemKey(names.getOrPut(r.value3()!!) { r.value3()!! }, r.value4()!!),
                        r.value5() ?: 0.0,
                    )
                    progress.advance()
                }
            }
        progress.endedIfLong()
    }

    /**
     * The candidates of the [pairs], the smaller key first: those of their first works by the table's key, the pairs
     * asked picked of them.
     */
    fun ofPairs(pairs: Collection<Pair<ItemKey, ItemKey>>): List<DuplicateCandidate> {
        val asked = pairs.toHashSet()
        return firstOf(pairs.map { it.first }).filter { it.pair in asked }
    }

    /**
     * The candidates of which either work is among the [items]: of one work's items, say. Those of them as the first
     * work and as the second in one query: the table, of no index, is a pass of its columns a query.
     */
    fun ofItems(items: Collection<ItemKey>): List<DuplicateCandidate> {
        val c = DUPLICATE_CANDIDATE
        if (items.isEmpty()) return emptyList()
        return read(keyIn(c.SOURCE, c.ITEM_ID, items).or(keyIn(c.OTHER_SOURCE, c.OTHER_ITEM_ID, items)))
    }

    /** The candidates the [items] are the first works of, in one query. */
    private fun firstOf(items: Collection<ItemKey>): List<DuplicateCandidate> {
        val c = DUPLICATE_CANDIDATE
        return if (items.isEmpty()) emptyList() else read(keyIn(c.SOURCE, c.ITEM_ID, items))
    }

    /**
     * The user's word on every pair of [pairs] as kept with it ([PairScore]): of a pair of none, none. The answered
     * candidates of their first works read in one query, the pairs asked picked of them: a query a pair was a pass of
     * the table a pair — 642 of them 11 s of a page of the authors' offers (2026-11-24).
     */
    fun wordsOf(pairs: Collection<Pair<ItemKey, ItemKey>>): Said {
        val c = DUPLICATE_CANDIDATE
        val words = HashMap<Pair<ItemKey, ItemKey>, DuplicateAnswer>()
        val derived = HashSet<Pair<ItemKey, ItemKey>>()
        if (pairs.isEmpty()) return Said(words, derived)
        val asked = pairs.toHashSet()
        db.select(c.SOURCE, c.ITEM_ID, c.OTHER_SOURCE, c.OTHER_ITEM_ID, c.ANSWER, c.ANSWER_DERIVED)
            .from(c)
            .where(c.ANSWER.isNotNull, keyIn(c.SOURCE, c.ITEM_ID, asked.map { it.first }))
            .fetch()
            .forEach { r ->
                val pair = ItemKey(r.value1()!!, r.value2()!!) to ItemKey(r.value3()!!, r.value4()!!)
                if (pair in asked) {
                    words[pair] = DuplicateAnswer.valueOf(r.value5()!!)
                    if (r.value6()!!) derived += pair
                }
            }
        return Said(words, derived)
    }

    /**
     * Of the works [items], those whose key is the [source] and the [id]: the two as one key ("<source>|<id>", no
     * source's name holds the bar) in one list, which DuckDB looks up by a hash — a list of ids of every site, the
     * sites ORed, it compared every row with every id: 640 keys 1 s, 3000 keys 5-12 s, against 18 and 40 ms
     * (2026-11-24, 2.6 million rows).
     */
    private fun keyIn(source: Field<String?>, id: Field<Long?>, items: Collection<ItemKey>): Condition =
        DSL.concat(source, DSL.inline(BAR), id).`in`(items.mapTo(HashSet()) { "${it.source}$BAR${it.id}" })

    /**
     * The candidates the user's word is on as the search or the last answer left it, with the word: what the models of
     * the answers are fitted on.
     */
    fun answered(): List<Pair<DuplicateCandidate, DuplicateAnswer>> {
        val c = DUPLICATE_CANDIDATE
        val words = HashMap<Pair<ItemKey, ItemKey>, DuplicateAnswer>()
        db.select(c.SOURCE, c.ITEM_ID, c.OTHER_SOURCE, c.OTHER_ITEM_ID, c.ANSWER)
            .from(c)
            .where(c.ANSWER.isNotNull)
            .fetch { r ->
                words[ItemKey(r.value1()!!, r.value2()!!) to ItemKey(r.value3()!!, r.value4()!!)] =
                    DuplicateAnswer.valueOf(r.value5()!!)
            }
        return read(c.ANSWER.isNotNull).mapNotNull { d -> words[d.pair]?.let { d to it } }
    }

    /**
     * The candidates both works of which are among the [items]: of the works of two authors, say; by the keys of the
     * works, either first or second.
     */
    fun among(items: Collection<ItemKey>): List<DuplicateCandidate> {
        val all = items.toHashSet()
        return ofItems(all).filter { it.first in all && it.second in all }
    }

    /** The candidates the [condition] picks. */
    private fun read(condition: Condition): List<DuplicateCandidate> =
        ArrayList<DuplicateCandidate>().also { out -> stream(condition) { out += it } }

    /** The candidates the [condition] picks, streamed to [action]. */
    private fun stream(condition: Condition, action: (DuplicateCandidate) -> Unit) {
        val names = HashMap<String, String>()
        val one = { s: String -> names.getOrPut(s) { s } }
        val c = DUPLICATE_CANDIDATE
        db.select(
                c.SOURCE,
                c.ITEM_ID,
                c.OTHER_SOURCE,
                c.OTHER_ITEM_ID,
                c.TITLE,
                c.DESCRIPTION,
                c.SIZE,
                c.FACETS,
                c.FOUND_FOR,
                c.SAME_AUTHOR,
                c.TITLE_WITHIN,
                c.TITLE_HOLDING,
                c.AUTHORS_ALIKE,
                c.AUTHORS_WITHIN,
                c.AUTHORS_HOLDING,
                c.TITLE_VECTOR,
                c.DESCRIPTION_LETTERS,
                c.FANDOM_LETTERS,
                c.CHARACTER_LETTERS,
                c.PARTLY_SAME_AUTHOR,
                c.WORDS,
                c.OTHER_WORDS,
                c.MANNER,
            )
            .from(c)
            .where(condition)
            .fetchSize(FETCH)
            .fetchLazy()
            .use { cursor ->
                cursor.forEach { r ->
                    action(
                        DuplicateCandidate(
                            ItemKey(one(r[c.SOURCE]!!), r[c.ITEM_ID]!!),
                            ItemKey(one(r[c.OTHER_SOURCE]!!), r[c.OTHER_ITEM_ID]!!),
                            r[c.TITLE]!!,
                            r[c.DESCRIPTION],
                            r[c.SIZE],
                            r[c.FACETS]?.let { numbers(it, one) }.orEmpty(),
                            r[c.FOUND_FOR]!!.toInt(),
                            r[c.SAME_AUTHOR]!!,
                            r[c.TITLE_WITHIN] ?: 0f,
                            r[c.TITLE_HOLDING] ?: 0f,
                            lexical(r[c.AUTHORS_ALIKE], r[c.AUTHORS_WITHIN], r[c.AUTHORS_HOLDING]),
                            r[c.TITLE_VECTOR],
                            letters(r[c.DESCRIPTION_LETTERS], r[c.FANDOM_LETTERS], r[c.CHARACTER_LETTERS]),
                            r[c.PARTLY_SAME_AUTHOR]!!,
                            r[c.WORDS],
                            r[c.OTHER_WORDS],
                            r[c.MANNER],
                        )
                    )
                }
            }
    }

    private companion object {
        /** What parts the source and the id of a work in one key. */
        const val BAR = "|"

        const val FETCH = 5000
    }
}
