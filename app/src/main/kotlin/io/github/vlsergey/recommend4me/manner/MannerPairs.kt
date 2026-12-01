package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.duplicate.PairFeatures
import io.github.vlsergey.recommend4me.duplicate.PairLayout
import io.github.vlsergey.recommend4me.duplicate.PairLearning
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.TypeStore
import kotlin.math.abs

/** A side of a pair as its manner reads: the language of its top and its shifts from the language's. */
private class SideShifts(val language: String, val shifts: FloatArray)

/**
 * THE MANNERS OF THE TWO OF A PAIR, as features of a model of pairs (owner, 2026-12-01: "will the tops of the words
 * help the search of the duplicates, of the works and of the authors? the comparison with the top of the language, when
 * both sides have one; else noughts"): of every word of the first [TypeManners.WORDS] of the language's top, how far
 * the two's shifts from it are apart ([NAMES], "manner:<k>"), their mean ("manner") and that both have a top of one
 * language ("manner?"); noughts of a pair either side of which has none, or the two of other languages.
 */
object MannerPairs {
    const val MEAN = "manner"
    const val HAS = "manner?"

    /** The names of the features, in their order. */
    val NAMES: List<String> = (0 until TypeManners.WORDS).map { "manner:$it" } + listOf(MEAN, HAS)

    /** The [learning] with the manners of its pairs, [extra] of every one in its order. */
    fun with(learning: PairLearning, extra: List<FloatArray>): PairLearning =
        PairLearning(
            PairLayout(learning.layout.names + NAMES),
            learning.pairs.mapIndexed { k, p -> PairFeatures(p.values + extra[k], p.alike) },
            learning.said,
        )

    /** The manners of the pairs of works [pairs], their tops read by their numbers, by the tops of the [snapshot]. */
    fun ofWorks(type: TypeStore, snapshot: LanguageSnapshot, pairs: List<Pair<ItemKey, ItemKey>>): List<FloatArray> {
        val numbers = type.works.worksOf(pairs.flatMap { listOf(it.first, it.second) }.distinct())
        val sides =
            type.mannerTops.works
                .of(numbers.values)
                .mapNotNull { (work, kept) ->
                    snapshot.shifts(kept.made.language, TypeManners.WORDS)?.let {
                        work to SideShifts(kept.made.language, it.of(kept.top))
                    }
                }
                .toMap()
        return pairs.map { (a, b) -> features(numbers[a]?.let(sides::get), numbers[b]?.let(sides::get)) }
    }

    /**
     * The manners of pairs of sides each the works [pairs] name — an author's, or the part of one a merge brought —,
     * each side's top the sum of its works' tops, read by their numbers, in the language most of its words are of.
     */
    fun ofWorkSets(
        type: TypeStore,
        snapshot: LanguageSnapshot,
        pairs: List<Pair<Collection<ItemKey>, Collection<ItemKey>>>,
    ): List<FloatArray> {
        val numbers = type.works.worksOf(pairs.flatMap { it.first + it.second }.distinct())
        val tops = type.mannerTops.works.of(numbers.values)
        fun side(items: Collection<ItemKey>): SideShifts? {
            val own = items.mapNotNull(numbers::get).distinct().mapNotNull(tops::get)
            if (own.isEmpty()) return null
            val sum = WordSums().also { sums -> own.forEach { sums.add(it.top) } }.top()
            val language = own.groupingBy { it.made.language }.eachCount().maxByOrNull { it.value }!!.key
            return snapshot.shifts(language, TypeManners.WORDS)?.let { SideShifts(language, it.of(sum)) }
        }
        return pairs.map { (a, b) -> features(side(a), side(b)) }
    }

    /** The features of two sides: of both of one language, how far their shifts are apart; else noughts. */
    private fun features(a: SideShifts?, b: SideShifts?): FloatArray {
        val out = FloatArray(NAMES.size)
        if (a == null || b == null || a.language != b.language) return out
        var sum = 0.0
        for (k in 0 until TypeManners.WORDS) {
            out[k] = abs(a.shifts[k] - b.shifts[k])
            sum += out[k]
        }
        out[TypeManners.WORDS] = (sum / TypeManners.WORDS).toFloat()
        out[TypeManners.WORDS + 1] = 1f
        return out
    }
}
