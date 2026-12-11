package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.author.AuthorRepository.Companion.pair
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_AUTHOR_DISTINCT
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/**
 * The pairs of normalized authors the user told apart — or said are partly one, a part of the works of one the other's
 * — in the dictionaries: never offered as one again, never merged by a place an author's page lists.
 */
class AuthorDistinctions(private val db: DSLContext) {

    /**
     * The two told apart — or, [partly], a part of the works of one the other's — in place of the word said before,
     * said by the user by hand or by the model named [saidBy].
     */
    fun tell(a: Long, b: Long, partly: Boolean, now: Instant, saidBy: String?) {
        val (first, second) = pair(a, b)
        val d = NORMALIZED_AUTHOR_DISTINCT
        db.insertInto(d)
            .set(d.FIRST_AUTHOR, first)
            .set(d.OTHER_AUTHOR, second)
            .set(d.PARTLY, partly)
            .set(d.SAID_AT, now)
            .set(d.SAID_BY, saidBy)
            .onDuplicateKeyUpdate()
            .set(d.PARTLY, partly)
            .set(d.SAID_AT, now)
            .set(d.SAID_BY, saidBy)
            .execute()
    }

    /** The word said of the two taken back. */
    fun takeBack(a: Long, b: Long) {
        val (first, second) = pair(a, b)
        val d = NORMALIZED_AUTHOR_DISTINCT
        db.deleteFrom(d).where(d.FIRST_AUTHOR.eq(first), d.OTHER_AUTHOR.eq(second)).execute()
    }

    /**
     * The pairs among the [authors] told apart or said to be partly one, the smaller id first, with whether it is the
     * latter: by the index of the first of the pair.
     */
    fun toldOf(authors: Collection<Long>): Map<Pair<Long, Long>, Boolean> {
        val d = NORMALIZED_AUTHOR_DISTINCT
        val among = authors.toSet()
        return among
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(d.FIRST_AUTHOR, d.OTHER_AUTHOR, d.PARTLY).from(d).where(d.FIRST_AUTHOR.oneOf(chunk)).fetch()
            }
            .filter { it.value2() in among }
            .associate { (it.value1()!! to it.value2()!!) to it.value3()!! }
    }

    /**
     * Of the [pairs] — the smaller id first — those told apart or said to be partly one by a model, not by the user's
     * hand: the model's name, by the key of the pair.
     */
    fun saidByOf(pairs: Collection<Pair<Long, Long>>): Map<Pair<Long, Long>, String> {
        val d = NORMALIZED_AUTHOR_DISTINCT
        return pairs
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(d.FIRST_AUTHOR, d.OTHER_AUTHOR, d.SAID_BY)
                    .from(d)
                    .where(WholeKeys.of(d.FIRST_AUTHOR, d.OTHER_AUTHOR, chunk.groupBy({ it.first }, { it.second })))
                    .and(d.SAID_BY.isNotNull)
                    .fetch()
            }
            .associate { (it.value1()!! to it.value2()!!) to it.value3()!! }
    }

    /** Every pair told apart or said to be partly one, the smaller id first, with whether it is the latter. */
    fun told(): Map<Pair<Long, Long>, Boolean> {
        val d = NORMALIZED_AUTHOR_DISTINCT
        return db.select(d.FIRST_AUTHOR, d.OTHER_AUTHOR, d.PARTLY)
            .from(d)
            .fetchMap({ it.value1()!! to it.value2()!! }, { it.value3()!! })
    }

    private companion object {
        /** The authors asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 500
    }
}
