package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.duplicate.Lexical
import io.github.vlsergey.recommend4me.duplicate.PairFeatures
import io.github.vlsergey.recommend4me.duplicate.PairLayout
import io.github.vlsergey.recommend4me.duplicate.Trigrams

/**
 * One side of a pair of authors as the model of pairs reads it: the accounts on the sites it is of — of a normalized
 * author every one, of a part of one the user merged those the merge brought ([MergedSides]) —, the trigrams of their
 * names ([names]), how many works they wrote ([works]), and the site most of them are on ([site]).
 */
internal class AuthorSideFeatures(val names: List<Trigrams>, val works: Int, val site: String)

/**
 * THE FEATURES OF A PAIR OF AUTHORS, as every model of pairs learns of them (owner, 2026-11-30: the duplicates of the
 * works and of the authors by the same plugins of pairs, "the authors giving some features and the books others"): how
 * alike their names are letter by letter — the likest two of their accounts' names, and how much of either the other's
 * is ([NAME], [NAME_WITHIN], [NAME_HOLDING]) —, how many pairs of their works the user said are one, of 0..1
 * ([MATCHING]: n / (n + 1)), the chances of the rest summed so ([EXPECTED]), the smaller number of their works over the
 * larger ([WORKS]), and the sites most of their works are on ([sites]). How alike they are as a whole — what a model
 * before any answer goes by —: the mean of the names, the matching and the expected.
 */
internal class AuthorPairs(sitePairs: Collection<String>) {
    val layout = PairLayout(HEAD + sitePairs.sorted())

    /** The features of the authors [a] and [b], of the pairs of their works counted in [tally]. */
    fun features(a: AuthorSideFeatures, b: AuthorSideFeatures, tally: Tally?): PairFeatures {
        val v = FloatArray(layout.size)
        val name = likest(a.names, b.names)
        val matching = share(tally?.matching?.toDouble() ?: 0.0)
        val expected = share(tally?.expected ?: 0.0)
        name?.let {
            v[NAME_AT] = it.alike
            v[NAME_AT + 1] = it.within
            v[NAME_AT + 2] = it.holding
        }
        v[MATCHING_AT] = matching.toFloat()
        v[EXPECTED_AT] = expected.toFloat()
        val (fewer, more) = listOf(a.works, b.works).sorted()
        if (more > 0) v[WORKS_AT] = fewer.toFloat() / more
        layout.places[sites(a.site, b.site)]?.let { v[it] = 1f }
        return PairFeatures(v, ((name?.alike ?: 0f) + matching + expected) / ALIKE_PARTS)
    }

    companion object {
        const val NAME = "name"
        const val NAME_WITHIN = "nameWithin"
        const val NAME_HOLDING = "nameHolding"
        const val MATCHING = "matching"
        const val EXPECTED = "expected"
        const val WORKS = "works"

        /** The features every pair of authors has, before those of its sites. */
        private val HEAD = listOf(NAME, NAME_WITHIN, NAME_HOLDING, MATCHING, EXPECTED, WORKS)
        private const val NAME_AT = 0
        private const val MATCHING_AT = 3
        private const val EXPECTED_AT = 4
        private const val WORKS_AT = 5

        /** The layers how alike two authors are as a whole is the mean of. */
        private const val ALIKE_PARTS = 3

        /** The feature of the sites most of the two's works are on, whichever is the first: "sites:<site>|<site>". */
        fun sites(site: String, other: String) = "sites:" + listOf(site, other).sorted().joinToString("|")

        /** Of a count of 0 and up, a share of 0..1: n / (n + 1). */
        private fun share(n: Double) = n / (n + 1)

        /** The likest two names of the two sides, by how alike they are; none when either has none. */
        private fun likest(a: List<Trigrams>, b: List<Trigrams>): Lexical? =
            a.flatMap { x -> b.map { y -> x.lexical(y) } }.maxByOrNull { it.alike }
    }
}
