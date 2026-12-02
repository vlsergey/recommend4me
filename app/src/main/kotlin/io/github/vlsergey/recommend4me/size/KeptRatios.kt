package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.duplicate.ComparedValues
import io.github.vlsergey.recommend4me.manner.TextCounts
import io.github.vlsergey.recommend4me.part.CharClasses
import kotlin.math.exp

/**
 * THE MODEL OF THE WORDS TO A CHARACTER AS ITS READERS USE IT: its weight of every feature by the feature's name, as it
 * was kept ([WorkSizeRepository]). A site item's features are its site and the values the index of the list holds of
 * it, unified across the sites as the search of duplicates compares them ([ComparedValues]) — its languages and its
 * tags (owner, 2026-11-20: "let it be unified"; "for the duplicates we need a site item and its size, not a work's"):
 * what a reader of the index has of every item already, no ratio kept of every work; and what its normalized authors'
 * other texts are made of, read by its reader ([TextCounts], owner, 2026-12-02).
 */
class KeptRatios(private val weights: Map<String, Double>) {
    /** Whether a model was fitted and kept. */
    val fitted: Boolean
        get() = weights.isNotEmpty()

    /** The characters a work's own count weighs as much as the model by ([WordsPerChar.sample]). */
    private val sample = weights[WordsPerChar.SAMPLE] ?: 0.0

    /** How the site [source] counts the characters ([CharRule]), as kept; none of a site that states none. */
    private fun ruleOf(source: String): CharRule? {
        val coefficients = DoubleArray(CharClasses.NAMES.size) { weights[CharRule.nameOf(source, it)] ?: Double.NaN }
        return if (coefficients.any { it.isNaN() }) null else CharRule(coefficients)
    }

    /** The weight of the feature [name]; nought of one the model did not learn a step of. */
    private fun weightOf(name: String?): Double = name?.let { weights[it] } ?: 0.0

    /**
     * The ratio of every item [compared] of the [source] — by the places of [ComparedValues.Compared.ids] —, of the
     * model, and of its own counted text ([textsOf]: the words and the characters of the items that have one; their
     * characters as the site counts them, of their classes [classesOf] by the site's rule) weighing over the model by
     * how many characters it counts; of no model kept, none.
     */
    internal fun of(
        source: String,
        compared: ComparedValues.Compared,
        /** The words and the characters of the items that have a text counted, read only of a model kept. */
        textsOf: () -> Map<Long, Pair<Double, Double>>,
        /** The classes of the characters of their texts, read only of a site of a rule kept or of a model of them. */
        classesOf: () -> Map<Long, IntArray>,
        /** What the texts of the normalized authors asked are made of, of those that have it ([TextCounts]). */
        textOf: (Collection<Long>) -> Map<Long, TextCounts>,
    ): DoubleArray? {
        if (!fitted) return null
        val rule = ruleOf(source)
        val ofTexts = WordsPerChar.TEXT_FEATURES.any { weightOf(it) != 0.0 }
        val classes = if (rule != null || ofTexts) classesOf() else emptyMap()
        val counted = textsOf()
        val texts = counted.mapValues { (id, own) ->
            val counted = rule?.let { r ->
                classes[id]?.let { c -> r.of(DoubleArray(c.size) { c[it].toDouble() }) }
            }
            if (counted != null && counted > 0) own.first to counted else own
        }
        // A value's weight looked up once a value, not once an item
        val byValue = DoubleArray(compared.names.size) { weightOf(compared.names[it]) }
        val base = weightOf(WordsPerChar.MEAN) + weightOf(WordsPerChar.SOURCE + source)
        val ofAuthors = if (ofTexts) authorsTexts(compared, counted, classes, textOf) else { _ -> 0.0 }
        return DoubleArray(compared.ids.size) { i ->
            var log = base + ofAuthors(i)
            for (v in compared.numbered[i]) log += byValue[v]
            val own = texts[compared.ids[i]]?.takeIf { it.first > 0 && it.second > 0 }
            exp(if (own == null) log else WordsPerChar.blended(own.first, own.second, log, sample))
        }
    }

    /**
     * Of every item [compared], by its place, what the other texts of its normalized authors ([textOf]) add to its
     * logarithm — of their texts but the item's own ([counted] words and characters, of its [classes]), as the model
     * learnt of them, each feature less its mean.
     */
    private fun authorsTexts(
        compared: ComparedValues.Compared,
        counted: Map<Long, Pair<Double, Double>>,
        classes: Map<Long, IntArray>,
        textOf: (Collection<Long>) -> Map<Long, TextCounts>,
    ): (Int) -> Double {
        val byTexts = WordsPerChar.TEXT_FEATURES.map(::weightOf)
        val scales =
            WordsPerChar.TEXT_FEATURES.map {
                WordsPerChar.Scale(
                    weightOf(WordsPerChar.centerOf(it)),
                    weights[WordsPerChar.spreadOf(it)]?.takeIf { s -> s > 0 } ?: 1.0,
                )
            }
        val authors = textOf(compared.authors.flatMap { it.asIterable() }.distinct())
        return { i ->
            val id = compared.ids[i]
            val own =
                counted[id]?.let { (words, chars) ->
                    TextCounts.of(words.toLong(), chars.toLong()) { classes[id]?.get(it)?.toLong() ?: 0 }
                }
            WordsPerChar.textsOf(compared.authors[i].asList().mapNotNull(authors::get), own)?.let { values ->
                values.indices.sumOf { k -> byTexts[k] * scales[k].of(values[k]) }
            } ?: 0.0
        }
    }
}
