package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_WORK_RELATION
import java.time.Instant
import org.jooq.DSLContext

/**
 * The user's word on two normalized works that stay two, in the dictionaries: different works, or related of a kind (a
 * translation, a part). A pair is kept the smaller id first ([pair]).
 */
class WorkRelations(private val db: DSLContext) {

    /** The user's word on the two works, in place of the one before. */
    fun say(a: Long, b: Long, kind: String, now: Instant) {
        val (first, second) = pair(a, b)
        val r = NORMALIZED_WORK_RELATION
        db.insertInto(r)
            .set(r.FIRST_WORK, first)
            .set(r.OTHER_WORK, second)
            .set(r.KIND, kind)
            .set(r.SAID_AT, now)
            .onDuplicateKeyUpdate()
            .set(r.KIND, kind)
            .set(r.SAID_AT, now)
            .execute()
    }

    /** The word on the two works taken back. */
    fun takeBack(a: Long, b: Long) {
        val (first, second) = pair(a, b)
        val r = NORMALIZED_WORK_RELATION
        db.deleteFrom(r).where(r.FIRST_WORK.eq(first), r.OTHER_WORK.eq(second)).execute()
    }

    /** The word on the two works; none when there is none. */
    fun word(a: Long, b: Long): String? {
        val (first, second) = pair(a, b)
        val r = NORMALIZED_WORK_RELATION
        return db.select(r.KIND).from(r).where(r.FIRST_WORK.eq(first), r.OTHER_WORK.eq(second)).fetchOne()?.value1()
    }

    /** The words on the pairs of works [pairs] said anything of, the smaller id first: by the key of the pairs. */
    /**
     * The pairs of the [works] the user said are [kind] — of either of the two —, the smaller id first: by the index of
     * the first works and of the other ones.
     */
    fun saidOf(works: Collection<Long>, kind: String): List<Pair<Long, Long>> {
        val r = NORMALIZED_WORK_RELATION
        return works
            .distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                listOf(r.FIRST_WORK, r.OTHER_WORK).flatMap { by ->
                    db.select(r.FIRST_WORK, r.OTHER_WORK).from(r).where(by.`in`(chunk), r.KIND.eq(kind)).fetch {
                        it.value1()!! to it.value2()!!
                    }
                }
            }
            .distinct()
    }

    fun wordsOf(pairs: Collection<Pair<Long, Long>>): Map<Pair<Long, Long>, String> {
        val r = NORMALIZED_WORK_RELATION
        val wanted = pairs.map { (a, b) -> pair(a, b) }.toSet()
        // By the first works, a list of single keys — H2 walks the whole table for a chain of "or" —, the pairs picked
        return wanted
            .map { it.first }
            .distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(r.FIRST_WORK, r.OTHER_WORK, r.KIND).from(r).where(r.FIRST_WORK.`in`(chunk)).fetch {
                    (it.value1()!! to it.value2()!!) to it.value3()!!
                }
            }
            .filter { it.first in wanted }
            .toMap()
    }

    /** Every word on two works, the smaller id first. */
    fun words(): Map<Pair<Long, Long>, String> {
        val r = NORMALIZED_WORK_RELATION
        return db.select(r.FIRST_WORK, r.OTHER_WORK, r.KIND)
            .from(r)
            .fetchMap({ it.value1()!! to it.value2()!! }, { it.value3()!! })
    }

    companion object {
        /** The pairs asked for by one query at most: a list of keys in a query, not a meaning. */
        private const val BATCH = 200

        /** The two works in the order a word on them is kept: the smaller id first. */
        fun pair(a: Long, b: Long): Pair<Long, Long> = if (a <= b) a to b else b to a

        /**
         * The works joined by chains of the [words] of the [kind] — two works said one series, and one of them with a
         * third, are one series of three —, each group of two works or more.
         */
        fun chains(words: Map<Pair<Long, Long>, String>, kind: String): List<Set<Long>> {
            val parent = HashMap<Long, Long>()
            fun root(w: Long): Long {
                var r = w
                while (parent[r] != null && parent[r] != r) r = parent[r]!!
                parent[w] = r
                return r
            }
            words.forEach { (pair, k) ->
                if (k == kind) {
                    val x = root(pair.first)
                    val y = root(pair.second)
                    if (x != y) parent[x] = y
                }
            }
            return parent.keys.groupBy(::root).values.map { it.toSet() }
        }
    }
}
