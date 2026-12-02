package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.TypeStore
import kotlin.math.abs

/**
 * A side of a pair as its manner reads it: the language of its top, its shifts from the language's top over its first
 * words ([LanguageShifts]), and the share those words have in the language.
 */
class SideManner(
    val language: String,
    val shifts: FloatArray,
    val ofLanguage: Double,
    /** What the side's texts are made of ([TextCounts]); none of a top kept before they were counted. */
    val text: TextCounts? = null,
)

/**
 * THE MANNERS OF THE TWO OF A PAIR, as features of a model of pairs (owner, 2026-12-01: "will the tops of the words
 * help the search of the duplicates, of the works and of the authors? the comparison with the top of the language, when
 * both sides have one; else noughts" — of the authors they did, "add it for the author"): of every word of the first
 * [TypeManners.WORDS] of the language's top, how far the two's shifts from it are apart ([NAMES], "manner:<k>"), their
 * mean ("manner") and that both have a top of one language ("manner?"); noughts of a pair either side of which has
 * none, or the two of other languages. How far apart the two are as the user is shown it ([divergence]): the share of
 * the use of those words the two differ by.
 */
object MannerPairs {
    const val MEAN = "manner"
    const val HAS = "manner?"

    /** The names of the features, in their order. */
    val NAMES: List<String> = (0 until TypeManners.WORDS).map { "manner:$it" } + listOf(MEAN, HAS)

    /**
     * A side of the [top] of the language it shares the most of its words with — of an author writing in two, the one
     * most of their words are of — by the tops of the [snapshot]; none of a language of no top.
     */
    fun side(snapshot: LanguageSnapshot, top: WordTop): SideManner? =
        snapshot.likeliest(top)?.let { language ->
            snapshot.shifts(language, TypeManners.WORDS)?.let {
                SideManner(language, it.of(top), it.firstShare(), top.text)
            }
        }

    /**
     * A side of the works [items] name — an author's, or the part of one a merge brought —, its top the sum of its
     * works' tops, read by their numbers; none of works of no top.
     */
    fun sideOfWorks(type: TypeStore, snapshot: LanguageSnapshot, items: Collection<ItemKey>): SideManner? {
        val numbers = type.works.worksOf(items).values.distinct()
        val tops = type.mannerTops.works.of(numbers).values
        if (tops.isEmpty()) return null
        return side(snapshot, WordSums().also { sums -> tops.forEach { sums.add(it.top) } }.top(WordTop.WORDS))
    }

    /** The two sides, both of one language; none else. */
    private fun comparable(a: SideManner?, b: SideManner?): Pair<SideManner, SideManner>? =
        if (a != null && b != null && a.language == b.language) a to b else null

    /** The features of two sides: of both of one language, how far their shifts are apart; else noughts. */
    fun features(a: SideManner?, b: SideManner?): FloatArray {
        val out = FloatArray(NAMES.size)
        val (x, y) = comparable(a, b) ?: return out
        var sum = 0.0
        for (k in 0 until TypeManners.WORDS) {
            out[k] = abs(x.shifts[k] - y.shifts[k])
            sum += out[k]
        }
        out[TypeManners.WORDS] = (sum / TypeManners.WORDS).toFloat()
        out[TypeManners.WORDS + 1] = 1f
        return out
    }

    /**
     * How far the manners of two sides are apart, as the user is shown it: of the language's first words, the share of
     * their use in the language the two's differ by — 0 of two alike; none of sides not both of one language.
     */
    fun divergence(a: SideManner?, b: SideManner?): Double? {
        val (x, y) = comparable(a, b)?.takeIf { it.first.ofLanguage > 0.0 } ?: return null
        var sum = 0.0
        for (k in 0 until TypeManners.WORDS) sum += abs(x.shifts[k] - y.shifts[k])
        return sum / x.ofLanguage
    }
}
