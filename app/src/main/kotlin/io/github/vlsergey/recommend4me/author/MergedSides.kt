package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.item.ItemKey

/**
 * WHAT THE USER SAID IS ONE PERSON, as the merges kept it: of every normalized author the user merged another into, the
 * authors of the sites each merge brought ([groups]: one side) against the rest of the author's (the other side) — a
 * pair the model of the authors' pairs learns is one ([AuthorChances]). The pairs of their works tell of the two sides
 * as of two authors ([add], as [AuthorEvidence]), counted by the authors of the sites, those of one work's writing
 * together left out: two writers of one work are not one by it.
 */
internal class MergedSides(
    private val library: AuthorLibrary,
    private val groups: Map<Long, List<Set<SiteAuthorRef>>>,
) {
    /** Of every author of the sites of a merged author, that author. */
    private val authorOf: Map<SiteAuthorRef, Long> =
        groups.flatMap { (id, sides) -> sides.flatten().map { it to id } }.toMap() +
            library.writersOf
                .flatMap { (work, writers) -> writers.map { (key, id) -> SiteAuthorRef(work.source, key) to id } }
                .filter { (_, id) -> id in groups }

    /** Of every two authors of the sites of one merged author — the smaller first —, the pairs of their works. */
    private val tallies = HashMap<Pair<SiteAuthorRef, SiteAuthorRef>, Tally>()

    /** The [pair] of works counted to every two authors of one merged author who wrote them apart. */
    fun add(pair: WorkPair) {
        val ofFirst = accountsOf(pair.first)
        val ofSecond = accountsOf(pair.second)
        for (a in ofFirst) for (b in ofSecond) {
            if (!apart(a, b, ofFirst, ofSecond) || authorOf[a] != authorOf[b]) continue
            val tally = tallies.getOrPut(if (key(a) <= key(b)) a to b else b to a) { Tally() }
            if (pair.answer != null) tally.matching++ else tally.expected += pair.chance ?: 0.0
        }
    }

    /**
     * Every pair said one person by a merge: of every merged author, the authors of the sites a merge brought and the
     * rest of the author's who wrote works, with the pairs of their works counted between the two.
     */
    fun pairs(): List<MergedPair> = groups.flatMap { (id, sides) ->
        val all = authorOf.filterValues { it == id }.keys
        sides.mapNotNull { side ->
            val brought = side.intersect(all)
            val rest = all - side
            if (brought.isEmpty() || rest.isEmpty()) return@mapNotNull null
            val tally = Tally()
            tallies.forEach { (two, t) ->
                if (authorOf[two.first] == id && (two.first in brought) != (two.second in brought)) {
                    tally.matching += t.matching
                    tally.expected += t.expected
                }
            }
            MergedPair(id, brought, rest, tally)
        }
    }

    /** Whether [a] of the first work and [b] of the second wrote them apart: two, neither a writer of the other's. */
    private fun apart(a: SiteAuthorRef, b: SiteAuthorRef, ofFirst: Set<SiteAuthorRef>, ofSecond: Set<SiteAuthorRef>) =
        a != b && b !in ofFirst && a !in ofSecond

    /** The authors of the sites of merged authors who wrote the [work]. */
    private fun accountsOf(work: ItemKey): Set<SiteAuthorRef> =
        library.writersOf[work]
            .orEmpty()
            .keys
            .map { SiteAuthorRef(work.source, it) }
            .filterTo(HashSet()) { it in authorOf }

    private fun key(a: SiteAuthorRef) = a.source + "\u0000" + a.author
}

/**
 * Two sides of one person the user merged — the normalized [author], the authors of the sites of each — and the pairs
 * of their works.
 */
internal class MergedPair(
    val author: Long,
    val brought: Set<SiteAuthorRef>,
    val rest: Set<SiteAuthorRef>,
    val tally: Tally,
)
