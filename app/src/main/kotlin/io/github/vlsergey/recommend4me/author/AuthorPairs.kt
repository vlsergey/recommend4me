package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.duplicate.Lexical
import io.github.vlsergey.recommend4me.duplicate.PairFeatures
import io.github.vlsergey.recommend4me.duplicate.PairLayout
import io.github.vlsergey.recommend4me.duplicate.Trigrams
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.MannerPairs
import io.github.vlsergey.recommend4me.manner.SideManner

/**
 * One side of a pair of authors as the model of pairs reads it: of the accounts on the sites it is of — of a normalized
 * author every one, of a part of one the user merged those the merge brought ([MergedSides]) — the trigrams of their
 * names ([names]) and of the names in Latin letters ([latin]), the works they wrote ([works]), the sites they are on
 * ([sites]) and the one most of the works are on ([site]), and the other authors who wrote some of the works with them
 * ([coauthors]).
 */
internal class AuthorSideFeatures(
    val names: List<Trigrams>,
    val latin: List<Trigrams>,
    val works: Set<ItemKey>,
    val sites: Set<String>,
    val site: String,
    val coauthors: Set<Long>,
    /** The manner of the author's works: their top's shifts from their language's; none of no top. */
    val manner: SideManner? = null,
)

/**
 * THE FEATURES OF A PAIR OF AUTHORS, as every model of pairs learns of them (owner, 2026-11-30: the duplicates of the
 * works and of the authors by the same models, "the authors giving some features and the books others"): how alike
 * their names are letter by letter — the likest two of their accounts' names, and how much of either the other's is
 * ([NAME], [NAME_WITHIN], [NAME_HOLDING]) — and how alike in Latin letters ([NAME_LATIN]); how many pairs of their
 * works the user said are one, of 0..1 ([MATCHING]: n / (n + 1)), the chances of the rest summed so ([EXPECTED]), and
 * how much of the works of the one of fewer the two make ([COVERED]); the smaller number of their works over the larger
 * ([WORKS]), the smaller and the larger as shares ([SMALLER], [LARGER]); the works they wrote together ([COAUTHORED]),
 * the other authors both wrote with ([COMMON_COAUTHORS]); whether they are on a site both ([SAME_SITE]: one person has
 * one account of a site, nearly always); and the sites most of their works are on ([sites]). How alike they are as a
 * whole — what a model before any answer goes by —: the mean of the names, the matching and the expected.
 *
 * Measured on the 1711 pairs of authors the user answered (owner, 2026-11-30: "think and experiment which features
 * raise the quality"): the concordance of the folds held out rose from 0.976 to 0.995 of a logistic model, from 0.982
 * to 0.992 of boosted trees, most of it of [SAME_SITE], [COVERED] and [NAME_LATIN]; two names the same and the
 * universes of the works added nothing beyond their errors, and are not features. The manners of the two (owner,
 * 2026-12-01, [MannerPairs]: how far their shifts from their language's top are apart) took the concordance of every
 * scorer up on the 1825 pairs answered — of boosted trees 0.9936 to 0.9957, of the kernel 0.9961 to 0.9965.
 */
internal class AuthorPairs(sitePairs: Collection<String>) {
    val layout = PairLayout(HEAD + MannerPairs.NAMES + sitePairs.sorted())

    /** Where the features of the manners begin. */
    private val mannerAt = layout.places.getValue(MannerPairs.NAMES.first())

    /** The features of the authors [a] and [b], of the pairs of their works counted in [tally]. */
    fun features(a: AuthorSideFeatures, b: AuthorSideFeatures, tally: Tally?): PairFeatures {
        val v = FloatArray(layout.size)
        fun put(name: String, x: Double) {
            v[layout.places.getValue(name)] = x.toFloat()
        }
        val name = likest(a.names, b.names)
        name?.let {
            put(NAME, it.alike.toDouble())
            put(NAME_WITHIN, it.within.toDouble())
            put(NAME_HOLDING, it.holding.toDouble())
        }
        likest(a.latin, b.latin)?.let { put(NAME_LATIN, it.alike.toDouble()) }
        val matched = (tally?.matching ?: 0) + (tally?.expected ?: 0.0)
        val matching = share(tally?.matching?.toDouble() ?: 0.0)
        val expected = share(tally?.expected ?: 0.0)
        put(MATCHING, matching)
        put(EXPECTED, expected)
        val (fewer, more) = listOf(a.works.size, b.works.size).sorted()
        if (fewer > 0) put(COVERED, minOf(1.0, matched / fewer))
        if (more > 0) put(WORKS, fewer.toDouble() / more)
        put(SMALLER, share(fewer.toDouble()))
        put(LARGER, more / (more + LARGE))
        put(COAUTHORED, share(a.works.count { it in b.works }.toDouble()))
        put(COMMON_COAUTHORS, share(a.coauthors.count { it in b.coauthors }.toDouble()))
        if (a.sites.any { it in b.sites }) put(SAME_SITE, 1.0)
        MannerPairs.features(a.manner, b.manner).copyInto(v, mannerAt)
        layout.places[sites(a.site, b.site)]?.let { v[it] = 1f }
        return PairFeatures(v, ((name?.alike ?: 0f) + matching + expected) / ALIKE_PARTS)
    }

    companion object {
        const val NAME = "name"
        const val NAME_WITHIN = "nameWithin"
        const val NAME_HOLDING = "nameHolding"
        const val NAME_LATIN = "nameLatin"
        const val MATCHING = "matching"
        const val EXPECTED = "expected"
        const val COVERED = "covered"
        const val WORKS = "works"
        const val SMALLER = "smaller"
        const val LARGER = "larger"
        const val COAUTHORED = "coauthored"
        const val COMMON_COAUTHORS = "commonCoauthors"
        const val SAME_SITE = "sameSite"

        /** The features every pair of authors has, before those of its sites. */
        private val HEAD =
            listOf(
                NAME,
                NAME_WITHIN,
                NAME_HOLDING,
                NAME_LATIN,
                MATCHING,
                EXPECTED,
                COVERED,
                WORKS,
                SMALLER,
                LARGER,
                COAUTHORED,
                COMMON_COAUTHORS,
                SAME_SITE,
            )

        /** The number of works the larger side's share is half at. */
        private const val LARGE = 10.0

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
