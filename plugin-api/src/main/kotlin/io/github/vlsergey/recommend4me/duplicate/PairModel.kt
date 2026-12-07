package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.matrix.Cublas

/**
 * How alike two works are, of two sites or of one, layer by layer — what a model of pairs reads: how alike their titles
 * are letter by letter ([title], the cosine of their trigrams — user, 2026-11-18: the titles and the authors compared
 * as strings, not as vectors of meaning — and how much of either is the other's: [titleWithin], [titleHolding]), the
 * cosine of the vectors of their descriptions (none of a work without one), how near their sizes are — of every number
 * both have, the smaller over the larger, their mean (none when they share none) —, of every facet the sites share both
 * have the cosine of their values weighed by rarity ([facets], by the facet), whether the dictionary of authors gives
 * them one author ([sameAuthor]) or an author in part one with the other's ([partlySameAuthor]), how alike the names of
 * their authors are letter by letter ([authors]: none when either has none), and the sites they are of ([site] the
 * first's, [otherSite] the second's: a site and itself, or two sites). And of every text both by meaning and letter by
 * letter (owner, 2026-11-19: "for every text field both the trigram ones and the vector ones, shown and given to the
 * model of pairs"): the cosine of the vectors of their titles ([titleVector]: none when either has none, or of another
 * encoder), and of the other texts letter by letter ([letters], by [LetteredText]: of those both have). And how alike
 * the two are written (owner, 2026-12-07): the cosine of the shifts of their words' shares from their language's
 * ([manner]: none when either has no top of words, or the two are of two languages).
 */
class PairLayers(
    val title: Float,
    val description: Float?,
    val size: Float?,
    val facets: Map<String, Float>,
    val sameAuthor: Boolean,
    val site: String,
    val otherSite: String,
    val titleWithin: Float = 0f,
    val titleHolding: Float = 0f,
    val authors: Lexical? = null,
    val titleVector: Float? = null,
    val letters: Map<LetteredText, Float> = emptyMap(),
    val partlySameAuthor: Boolean = false,
    val manner: Float? = null,
)

/**
 * THE TEXTS OF A WORK COMPARED LETTER BY LETTER besides its title and the names of its authors, by the cosine of their
 * trigrams (owner, 2026-11-19): its description, the names the site gives its fandoms, the site's own line of its
 * characters and pairings. Of each a model reads also that both have it.
 */
enum class LetteredText {
    DESCRIPTION,
    FANDOMS,
    CHARACTERS,
}

/**
 * HOW ALIKE TWO STRINGS ARE LETTER BY LETTER, as near as their trigrams tell (user, 2026-11-18: approximately and
 * fast): the cosine of the counts of their trigrams ([alike]), how much of the first's trigrams are the second's
 * ([within]: 1 — the first is a substring of the second, as near as trigrams tell) and how much of the second's are the
 * first's ([holding]). The strings normalized before: lower case, every run of what is no letter nor digit one space,
 * trimmed.
 */
class Lexical(val alike: Float, val within: Float, val holding: Float) {
    companion object {
        /**
         * Of the [cosine] of two strings' trigram counts and the lengths of the counts ([first], [second]): the share
         * of either's trigrams the other has, of the product of the counts — at most one, a trigram counted twice in
         * one and once in the other, or two trigrams of one bucket, telling the share over.
         */
        fun of(cosine: Float, first: Float, second: Float): Lexical =
            Lexical(cosine, share(cosine, first, second), share(cosine, second, first))

        /** The share of the trigrams of the string of length [own] the other, of length [other], has. */
        fun share(cosine: Float, own: Float, other: Float): Float =
            if (own <= 0f) 0f else (cosine * other / own).coerceIn(0f, 1f)
    }
}

/**
 * THE FEATURES OF THE PAIRS OF A KIND, by name, in the order a pair's values are given ([PairFeatures.values]): of two
 * works ([WorkPairs]), of two authors — each kind its own features, one model of pairs learning of any (owner,
 * 2026-11-30: "the duplicates of the works and of the authors by the same plugins, the authors giving some features and
 * the books others").
 */
class PairLayout(val names: List<String>) {
    /** The place of every name. */
    val places: Map<String, Int> = names.withIndex().associate { it.value to it.index }

    val size: Int
        get() = names.size
}

/**
 * A PAIR AS A MODEL OF PAIRS READS IT: the values of its features in the order of its kind's [PairLayout] — nought of a
 * feature it has not, a fact of it (two sites, one author by the dictionary) one —, and how alike the two are as a
 * whole as its kind tells it, of 0..1 ([alike]): what a model before any answer goes by.
 */
class PairFeatures(val values: FloatArray, val alike: Double)

/** A model of pairs as the pairs of one [PairLayout] are scored by it, its weights laid out once: their chances. */
fun interface PairScorer {
    fun chance(pair: PairFeatures): Double
}

/**
 * A model of pairs fitted: how likely a pair is of its kind — one work, one series, one person. The chances of the
 * millions of pairs a search keeps are asked of many threads at once.
 */
interface FittedPairModel {
    /** The model as the pairs of the [layout] are scored. */
    fun scorer(layout: PairLayout): PairScorer

    /** Its state, for [PairModel.unpack] to read again. */
    fun pack(): ByteArray
}

/**
 * A pair a search kept: of the [site]'s [item]-th work (by the places of [PairSearch.sites] and of [SiteWorks.ids]),
 * the [otherSite]'s [other]-th, the likeliest of that site of the kinds whose bits [kinds] has — a bit a model, by its
 * place among those the search was given.
 */
class FoundPair(val site: Int, val item: Int, val otherSite: Int, val other: Int, val kinds: Int)

/**
 * THE SEARCH OF THE PAIRS OF WORKS that may be of a kind — one work, one series of works —, led by a model of a pair's
 * features ([PairFeatures], of [WorkPairs]) learnt from the user's answers on pairs. The application fits one model a
 * kind, every one the same way, and asks the search for all of them at once: every pair of works compared once, scored
 * by every model. The chances shown of the pairs it finds, and of the pairs of authors, are told by the scorers the
 * grades and interest are learnt by: the application's, not the plugin's.
 */
interface PairModel {
    /** Stable: kept with the fitted states. */
    val id: String

    /** What the model says of a pair before any answer that a pair is of the kind. */
    fun prior(): FittedPairModel

    /**
     * Learns of the [pairs] of the [layout] by the user's word on each ([said], in their order): true — of the kind,
     * false — not, null — not answered; nearly every pair a search keeps is not of the kind. Null when no pair is said
     * to be of it.
     */
    fun fit(layout: PairLayout, pairs: List<PairFeatures>, said: List<Boolean?>): FittedPairModel?

    /** A state kept by [FittedPairModel.pack]; null when it is not of this model's making. */
    fun unpack(bytes: ByteArray): FittedPairModel?

    /**
     * THE PAIRS OF THE [search]: of every work of every site, the work of any site — its own too, never itself —
     * likeliest by each of the [models] (of this model's making: [prior], [fit], [unpack]) — every pair compared once,
     * its layers made and scored by every model at once —, the works the user answered on passed over
     * ([PairSearch.answered]). On the [card] when there is one. Of a work, one [FoundPair] of every other work that is
     * the likeliest by some model — so as many as the models at most —, its [FoundPair.kinds] the bits of those models;
     * found for the work ([FoundPair.site], [FoundPair.item]). A work with no other work left to compare with: none.
     * How much of it is done told to [progress] as it goes, a share of the pairs compared.
     */
    fun search(
        search: PairSearch,
        models: List<FittedPairModel>,
        card: Cublas?,
        progress: (Double) -> Unit = {},
    ): List<FoundPair>
}
