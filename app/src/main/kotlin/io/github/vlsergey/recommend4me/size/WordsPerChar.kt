package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.manner.TextCounts
import kotlin.math.exp
import kotlin.math.ln

/**
 * THE FEATURES OF THE WORKS' SIZES BY THEIR NUMBERS: the mean the first ([WordsPerChar.MEAN]), then every site,
 * language, tag and what the texts of the authors are made of as it is met — a work's features numbers, not strings: of
 * 1.4 million works a string and a set a feature of every work (2026-11-20).
 */
class SizeFeatures {
    private val byName = HashMap<String, Int>()
    val names = ArrayList<String>()

    init {
        id(WordsPerChar.MEAN)
    }

    /** The number of the feature [name], given at its first meeting. */
    fun id(name: String): Int = byName.getOrPut(name) { names.size.also { names += name } }
}

/**
 * What a work tells of how long its words are: its [features] by their numbers ([SizeFeatures]) — the site, the
 * languages, the tags, each once, and what its authors' other texts are made of ([WordsPerChar.TEXT_FEATURES], of their
 * values in [values]) —, and the [words] of its [chars] known, of its text or of what the sites state.
 */
class SizeExample(
    val features: IntArray,
    val words: Double,
    val chars: Double,
    /** The value of every one of the [features], by its place; none: every one of 1. */
    val values: DoubleArray? = null,
) {
    val logRatio: Double
        get() = ln(words / chars)
}

/**
 * HOW MANY WORDS A WORK HAS TO A CHARACTER, spaces among the characters — a ridge regression of the logarithm of the
 * ratio over a work's features: of all the works one mean and each feature's step from it, each kind of feature held by
 * a penalty of its own; the penalties, and how much a work's own text weighs, worked out of the data ([SizeVariances])
 * — no number of the code's own (owner, 2026-11-20). A work's own numbers weigh over the model's by how many characters
 * they count: as much as [sample] of them weigh as the model.
 */
class WordsPerChar(internal val weights: DoubleArray, val sample: Double) {
    /**
     * The logarithm of the ratio of a work of these features, of their [values] — none: of 1 —: a feature met after the
     * fitting, none.
     */
    fun log(features: IntArray, values: DoubleArray? = null): Double {
        var sum = weights[0]
        features.forEachIndexed { k, f -> if (f < weights.size) sum += weights[f] * (values?.get(k) ?: 1.0) }
        return sum
    }

    /** The ratio of a work of these features, of their [values], of its [own] numbers when it has them. */
    fun of(features: IntArray, own: SizeExample?, values: DoubleArray? = null): Double {
        val model = log(features, values)
        return exp(if (own == null) model else blended(own.words, own.chars, model, sample))
    }

    /**
     * The weight of every feature the model learnt a step of, by the feature's name of [names], and its [sample] by
     * [SAMPLE]: what is kept.
     */
    fun named(names: List<String>): Map<String, Double> =
        weights.indices.filter { weights[it] != 0.0 }.associate { names[it] to weights[it] } + (SAMPLE to sample)

    /** The mean and the spread of a feature of a value: its value [of] them, of the scale of a feature a work has. */
    class Scale(val center: Double, val spread: Double) {
        fun of(value: Double) = (value - center) / spread
    }

    companion object {
        /**
         * The logarithm of the ratio of a text of its own [words] and [chars], and of the [model]'s: its own weighing
         * over the model's as its characters to the [sample]'s — of a [sample] without end, the model's alone (the
         * examples of a few works all on the model, no deviation of a work's own: 0/0 of every own count else).
         */
        fun blended(words: Double, chars: Double, model: Double, sample: Double): Double =
            if (sample.isInfinite()) model else (chars * ln(words / chars) + sample * model) / (chars + sample)

        /** The name [sample] is kept by among the weights: no feature is named so. */
        const val SAMPLE = "model.sample"

        /**
         * The beginnings of the features' names: a site's, of the values of the index as the search of duplicates
         * compares them ([io.github.vlsergey.recommend4me.duplicate.ComparedValues]) — the languages; any other value,
         * a tag — and of what the texts of a work's authors are made of ([TEXTS]).
         */
        const val SOURCE = "source:"
        const val LANGUAGE = StandardLanguages.KEY + ":"
        const val TEXTS = "texts:"

        /**
         * The features of what the other texts of a work's authors are made of (owner, 2026-12-02: their texts' counts
         * in place of their ids — "remove the authors"; "the mean is to be given by the categories, not only of the
         * characters"): the logarithm of their words over their characters, and of every class of their characters —
         * the letters, the punctuation, the spaces, the line breaks, the rest — its count per word; each less its mean
         * over its spread over the examples, kept with the model ([Scale]) — of every text of theirs but the work's
         * own, as of a work of no text of its own the model is asked of ([textsOf]).
         */
        val TEXT_FEATURES = listOf("ratio", "letters", "punctuation", "spaces", "breaks", "other").map { TEXTS + it }

        /**
         * The names the mean and the spread of the feature [name] are kept by among the weights ([Scale]): no feature
         * is named so.
         */
        fun centerOf(name: String) = "model.center:$name"

        fun spreadOf(name: String) = "model.spread:$name"

        /**
         * What the texts of a work's authors are made of, by [TEXT_FEATURES] — of their [authors]' texts together, less
         * the work's [own] text, of every author whose texts hold it —; none of no word or no character left.
         */
        fun textsOf(authors: List<TextCounts>, own: TextCounts?): DoubleArray? =
            if (authors.isEmpty()) null
            else
                featuresOf(
                    authors
                        .fold(TextCounts.NONE) { a, b -> a.plus(b) }
                        .plus(own ?: TextCounts.NONE, -authors.size.toLong())
                )

        /** The features of the texts of the [sum], by [TEXT_FEATURES]; none of no word or no character. */
        fun featuresOf(sum: TextCounts): DoubleArray? {
            val words = sum.words.toDouble()
            return if (sum.words <= 0 || sum.chars <= 0) null
            else
                doubleArrayOf(
                    ln(words / sum.chars),
                    sum.letters / words,
                    sum.punctuation / words,
                    sum.spaces / words,
                    sum.breaks / words,
                    sum.other / words,
                )
        }

        /** The feature every work has, the first of [SizeFeatures]. */
        const val MEAN = "mean"

        /**
         * The kinds of features, each of a penalty of its own: the sites, the languages, what the texts of a work's
         * authors are made of, the tags.
         */
        val KINDS = listOf("sites", "languages", "texts", "tags")

        /** The kind of every feature of [names], by [KINDS]; of the mean, none (-1): it is held by no penalty. */
        fun kindsOf(names: List<String>): IntArray = IntArray(names.size) { kindOf(names[it]) }

        /** The beginnings of the names of the features of every kind but the tags, in the order of [KINDS]. */
        private val PREFIXES = listOf(SOURCE, LANGUAGE, TEXTS)

        /** The kind of the feature [name], by [KINDS]: of the mean, none (-1); of any other value, a tag. */
        fun kindOf(name: String): Int =
            if (name == MEAN) -1
            else PREFIXES.indexOfFirst { name.startsWith(it) }.takeIf { it >= 0 } ?: KINDS.lastIndex

        /** The model of the [examples], their features named by [names], fitted on the processor ([SizeVariances]). */
        fun fit(examples: List<SizeExample>, names: List<String>): WordsPerChar {
            val rows = SizeRows(examples, names.size)
            val fitted = SizeVariances(rows, kindsOf(names), SizeRidge(rows, SizeOnProcessor(rows))).fit()
            return WordsPerChar(fitted.x, fitted.variances.sample)
        }

        /**
         * How far from the truth the logarithm of the ratio is told of a work the model did not see: the root of the
         * mean square of the errors on the tenth of the examples held out of its fitting; on the processor.
         */
        fun heldError(examples: List<SizeExample>, names: List<String>): Double {
            val rows = SizeRows(examples, names.size)
            return SizeVariances(rows, kindsOf(names), SizeRidge(rows, SizeOnProcessor(rows))).fit().held
        }
    }
}
