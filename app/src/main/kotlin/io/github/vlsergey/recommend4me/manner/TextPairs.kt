package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.duplicate.PairFeatures
import io.github.vlsergey.recommend4me.duplicate.PairLayout
import io.github.vlsergey.recommend4me.duplicate.PairLearning
import kotlin.math.abs
import kotlin.math.ln

/**
 * WHAT THE TEXTS OF THE TWO OF A PAIR ARE MADE OF, as features of a model of pairs (owner, 2026-12-02: an experiment —
 * "check whether the search of the authors' duplicates gains anything of it"): how far apart the logarithms of their
 * words over their characters are ("texts:ratio"), and of every class of their characters — the letters, the
 * punctuation, the spaces, the line breaks, the rest — how far apart their counts per word are; and that both have
 * texts ("texts?"). Noughts of a pair either side of which has no text counted.
 */
object TextPairs {
    const val HAS = "texts?"

    /** The names of the features, in their order. */
    val NAMES: List<String> =
        listOf("texts:ratio", "texts:letters", "texts:punctuation", "texts:spaces", "texts:breaks", "texts:other", HAS)

    /** The features of the two sides' texts [a] and [b]; noughts of a side of none. */
    fun features(a: TextCounts?, b: TextCounts?): FloatArray {
        val out = FloatArray(NAMES.size)
        val x = a?.takeIf(::counted)?.let(::rates)
        val y = b?.takeIf(::counted)?.let(::rates)
        if (x != null && y != null) {
            for (k in x.indices) out[k] = abs(x[k] - y[k]).toFloat()
            out[NAMES.lastIndex] = 1f
        }
        return out
    }

    /** Whether the [text] is counted: of a word and a character at least. */
    private fun counted(text: TextCounts) = text.words > 0 && text.chars > 0

    /** Of the [text], the logarithm of its words over its characters, and of every class its count per word. */
    private fun rates(text: TextCounts): DoubleArray {
        val words = text.words.toDouble()
        return doubleArrayOf(
            ln(words / text.chars),
            text.letters / words,
            text.punctuation / words,
            text.spaces / words,
            text.breaks / words,
            text.other / words,
        )
    }

    /** The [learning] with the features of the texts of every pair of it, [extra] in its order, after its own. */
    fun with(learning: PairLearning, extra: List<FloatArray>): PairLearning =
        PairLearning(
            PairLayout(learning.layout.names + NAMES),
            learning.pairs.mapIndexed { k, p -> PairFeatures(p.values + extra[k], p.alike) },
            learning.said,
        )
}
