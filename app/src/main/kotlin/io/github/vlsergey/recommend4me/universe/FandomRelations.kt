package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_DISTINCT
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_PARENT
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.draft.DictionaryChanges
import io.github.vlsergey.recommend4me.draft.DictionaryKind
import java.time.Instant
import org.jooq.DSLContext

/**
 * WHAT THE USER SAID ONE NORMALIZED FANDOM IS TO ANOTHER, in the user's dictionaries ([db]): one under another — a work
 * of the child is of the parent too — and two told apart, never offered as one again.
 */
class FandomRelations(private val db: DSLContext) {

    /** Every fandom's parents: child to parents, read whole by what [reads]. */
    fun parents(reads: WholeReads): Map<Long, Set<Long>> =
        reads
            .check("every fandom's parents")
            .let { _ -> db }
            .select(FANDOM_PARENT.CHILD, FANDOM_PARENT.PARENT)
            .from(FANDOM_PARENT)
            .fetch()
            .groupBy({ it.value1()!! }, { it.value2()!! })
            .mapValues { it.value.toSet() }

    /** The parents of the fandoms [ids], by the index of the children: child to parents, of those that have any. */
    fun parentsOf(ids: Collection<Long>): Map<Long, Set<Long>> =
        if (ids.isEmpty()) emptyMap()
        else
            db.select(FANDOM_PARENT.CHILD, FANDOM_PARENT.PARENT)
                .from(FANDOM_PARENT)
                .where(FANDOM_PARENT.CHILD.oneOf(ids))
                .fetch()
                .groupBy({ it.value1()!! }, { it.value2()!! })
                .mapValues { it.value.toSet() }

    /** The children of the fandom [id], by the index of the parents. */
    fun childrenOf(id: Long): Set<Long> =
        db.select(FANDOM_PARENT.CHILD).from(FANDOM_PARENT).where(FANDOM_PARENT.PARENT.eq(id)).fetchSet { it.value1()!! }

    /**
     * Every fandom above each of [ids], its parents' parents too, never itself: read up a level at a time by the keys —
     * not the whole dictionary of the fandoms for one pair.
     */
    fun ancestorsOf(ids: Collection<Long>): Map<Long, Set<Long>> {
        val out = ids.associateWith { LinkedHashSet<Long>() }
        // Of every fandom read, its parents: each level read once for every fandom asked
        val parents = HashMap<Long, Set<Long>>()
        var level = ids.toSet()
        while (level.isNotEmpty()) {
            val read = parentsOf(level - parents.keys)
            level.forEach { parents.putIfAbsent(it, read[it].orEmpty()) }
            level = read.values.flatten().filterTo(HashSet()) { it !in parents }
        }
        out.forEach { (id, above) ->
            var next = parents[id].orEmpty()
            while (next.isNotEmpty()) next = next.filter { above.add(it) }.flatMap { parents[it].orEmpty() }.toSet()
            above.remove(id)
        }
        return out
    }

    fun link(child: Long, parent: Long, now: Instant) {
        if (db.fetchExists(FANDOM_PARENT, FANDOM_PARENT.CHILD.eq(child), FANDOM_PARENT.PARENT.eq(parent))) return
        db.insertInto(FANDOM_PARENT)
            .set(FANDOM_PARENT.CHILD, child)
            .set(FANDOM_PARENT.PARENT, parent)
            .set(FANDOM_PARENT.LINKED_AT, now)
            .execute()
        DictionaryChanges(db).values(DictionaryKind.UNIVERSE, listOf(FandomRepository.value(child)), now)
    }

    fun unlink(child: Long, parent: Long) {
        db.deleteFrom(FANDOM_PARENT).where(FANDOM_PARENT.CHILD.eq(child), FANDOM_PARENT.PARENT.eq(parent)).execute()
        DictionaryChanges(db).values(DictionaryKind.UNIVERSE, listOf(FandomRepository.value(child)), Instant.now())
    }

    /** Every pair the user told apart, the smaller id first: read whole by what [reads]. */
    fun distinct(reads: WholeReads): Set<Pair<Long, Long>> =
        reads
            .check("every pair of fandoms told apart")
            .let { _ -> db }
            .select(FANDOM_DISTINCT.FIRST_FANDOM, FANDOM_DISTINCT.OTHER_FANDOM)
            .from(FANDOM_DISTINCT)
            .fetchSet { it.value1()!! to it.value2()!! }

    /** Whether the user told [a] and [b] apart. */
    fun apart(a: Long, b: Long): Boolean {
        val (first, other) = FandomRepository.pair(a, b)
        return db.fetchExists(FANDOM_DISTINCT, pairRow(first, other))
    }

    fun tellApart(a: Long, b: Long, now: Instant) {
        val (first, other) = FandomRepository.pair(a, b)
        val said = pairRow(first, other)
        if (db.fetchExists(FANDOM_DISTINCT, said)) return
        db.insertInto(FANDOM_DISTINCT)
            .set(FANDOM_DISTINCT.FIRST_FANDOM, first)
            .set(FANDOM_DISTINCT.OTHER_FANDOM, other)
            .set(FANDOM_DISTINCT.SAID_AT, now)
            .execute()
    }

    fun forgetApart(a: Long, b: Long) {
        val (first, other) = FandomRepository.pair(a, b)
        db.deleteFrom(FANDOM_DISTINCT).where(pairRow(first, other)).execute()
    }

    /**
     * The links and the pairs told apart of the fandom [from] made of [into] — what a merge keeps of it —, and its own
     * gone.
     */
    fun move(from: Long, into: Long, now: Instant) {
        // Of the fandom alone, by its keys: its parents, its children, the pairs it is of
        parentsOf(listOf(from))[from].orEmpty().filter { it != into }.forEach { link(into, it, now) }
        childrenOf(from).filter { it != into }.forEach { child -> link(child, into, now) }
        db.select(FANDOM_DISTINCT.FIRST_FANDOM, FANDOM_DISTINCT.OTHER_FANDOM)
            .from(FANDOM_DISTINCT)
            .where(FANDOM_DISTINCT.FIRST_FANDOM.eq(from).or(FANDOM_DISTINCT.OTHER_FANDOM.eq(from)))
            .fetch { it.value1()!! to it.value2()!! }
            .forEach { (a, b) ->
                if (a == from && b != into) tellApart(into, b, now)
                if (b == from && a != into) tellApart(a, into, now)
            }
        // Moved, they are taken from [from]: the database deletes nothing by itself (#38)
        db.deleteFrom(FANDOM_PARENT).where(FANDOM_PARENT.CHILD.eq(from).or(FANDOM_PARENT.PARENT.eq(from))).execute()
        db.deleteFrom(FANDOM_DISTINCT)
            .where(FANDOM_DISTINCT.FIRST_FANDOM.eq(from).or(FANDOM_DISTINCT.OTHER_FANDOM.eq(from)))
            .execute()
    }

    private companion object {
        /** The row of the pair [first], [other] told apart. */
        fun pairRow(first: Long, other: Long) =
            FANDOM_DISTINCT.FIRST_FANDOM.eq(first).and(FANDOM_DISTINCT.OTHER_FANDOM.eq(other))
    }
}
