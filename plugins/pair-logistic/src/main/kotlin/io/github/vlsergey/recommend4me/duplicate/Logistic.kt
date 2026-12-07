package io.github.vlsergey.recommend4me.duplicate

import kotlin.math.exp

/**
 * THE CHANCE A PAIR IS OF A KIND, by the user's answers: a logistic model of a pair's features, whatever its kind gives
 * ([PairFeatures]) — of two works how alike each layer is ([WorkPairs]: the titles, the descriptions, the size, every
 * facet the sites share apart, whether both have the layer at all, one author by the dictionary, the two sites), of two
 * authors their own — fitted on the pairs the user said are of the kind and those said not to be ([fit]): which feature
 * tells it, and how much, is learnt. [weights] by the name of the feature; null — the model before any answer
 * ([LogisticPairModel.prior]): how alike the two are as a whole stands for the chance. The chance of a learnt model is
 * its score as the answers tell it ([calibration]).
 */
internal class Logistic(
    val weights: Map<String, Double>?,
    val calibration: Calibration = Calibration.NONE,
) : FittedPairModel {

    /**
     * The model as the pairs of the [layout] are scored: of a learnt model its weights laid out by the places of the
     * features once — their sum by the values of a pair its logit, made a chance by the [calibration] —, else how alike
     * the two are as a whole ([PairFeatures.alike]). Named weights looked up a pair took 21 s of the 2.6 million pairs
     * of a search of the books (2026-11-22).
     */
    override fun scorer(layout: PairLayout): PairScorer {
        val w = weights ?: return PairScorer { it.alike }
        val constant = w[CONSTANT] ?: 0.0
        val laid = DoubleArray(layout.size) { w[layout.names[it]] ?: 0.0 }
        return PairScorer { pair ->
            var z = constant
            for (k in laid.indices) z += laid[k] * pair.values[k]
            calibration.chance(z)
        }
    }

    /**
     * The weights by name, a line each: "<name>=<weight>" — the text the application kept of the model before it came
     * from a plugin —, then the calibration's two ([SHIFT], [SLOPE]).
     */
    override fun pack(): ByteArray =
        (weights.orEmpty() + mapOf(SHIFT to calibration.shift, SLOPE to calibration.slope))
            .entries
            .joinToString("\n") { (name, w) -> "$name=$w" }
            .toByteArray(Charsets.UTF_8)

    /**
     * The model as a search weighs millions of pairs: of the [families] of facets by their places, its weights laid
     * out, no map made of a pair ([Laid]).
     */
    fun laid(families: List<String>): Laid {
        fun weight(name: String) = weights?.get(name) ?: 0.0
        return Laid(
            mean = weights == null,
            constant = weight(CONSTANT),
            title = weight(TITLE),
            titleWithin = weight(TITLE_WITHIN),
            titleHolding = weight(TITLE_HOLDING),
            authors = weight(AUTHORS),
            authored = weight(has(AUTHORS)),
            authorsWithin = weight(AUTHORS_WITHIN),
            authorsHolding = weight(AUTHORS_HOLDING),
            description = weight(DESCRIPTION),
            described = weight(has(DESCRIPTION)),
            size = weight(SIZE),
            sized = weight(has(SIZE)),
            author = weight(SAME_AUTHOR),
            facet = DoubleArray(families.size) { weight(facet(families[it])) },
            texts =
                TextWeights(
                    weight(TITLE_VECTOR),
                    weight(has(TITLE_VECTOR)),
                    weight(PARTLY_SAME_AUTHOR),
                    DoubleArray(LETTERED) { weight(letters(LetteredText.entries[it])) },
                    DoubleArray(LETTERED) { weight(has(letters(LetteredText.entries[it]))) },
                    weight(MANNER),
                    weight(has(MANNER)),
                ),
            faceted = DoubleArray(families.size) { weight(has(facet(families[it]))) },
            ofSites = weights.orEmpty().filterKeys { it.startsWith(SITES) },
        )
    }

    /**
     * A model's weights by the places of the facets: what a pair is scored by in a search — of a learnt model the
     * logit, as the chance orders the pairs, else ([mean]) the mean of the layers both have. The weights of the two
     * sites ([ofSites], by [sites]) are of every pair of the two alike: a search of two sites takes them into its
     * constant ([between]).
     */
    class Laid(
        private val mean: Boolean,
        val constant: Double,
        val title: Double,
        val titleWithin: Double,
        val titleHolding: Double,
        val authors: Double,
        val authored: Double,
        val authorsWithin: Double,
        val authorsHolding: Double,
        val description: Double,
        val described: Double,
        val size: Double,
        val sized: Double,
        val author: Double,
        val facet: DoubleArray,
        val faceted: DoubleArray,
        private val ofSites: Map<String, Double> = emptyMap(),
        /** The weights of the texts compared the other way and of an author in part one ([TextWeights]). */
        private val texts: TextWeights,
    ) {
        /**
         * The model as the works of the [site] against those of the [other] are scored: their weight in the constant.
         */
        fun between(site: String, other: String): Laid =
            Laid(
                mean,
                constant + (ofSites[sites(site, other)] ?: 0.0),
                title,
                titleWithin,
                titleHolding,
                authors,
                authored,
                authorsWithin,
                authorsHolding,
                description,
                described,
                size,
                sized,
                author,
                facet,
                faceted,
                texts = texts,
            )

        /**
         * The facets both have: the bits of [both]; of the f-th, how alike they are [valued] (f). The title's letters
         * [t]; the authors' names' [a], none when either has none. The titles by meaning and the descriptions letter by
         * letter, and an author in part one ([other]).
         */
        fun score(
            t: Lexical,
            a: Lexical?,
            d: Float,
            hasDescription: Boolean,
            s: Float,
            hasSize: Boolean,
            both: Long,
            valued: (Int) -> Float,
            sameAuthor: Boolean,
            other: OtherLayers = OtherLayers.NONE,
        ): Double {
            if (mean) {
                var sum = t.alike.toDouble()
                var layers = 1
                if (a != null) {
                    sum += a.alike
                    layers++
                }
                if (hasDescription) {
                    sum += d
                    layers++
                }
                if (hasSize) {
                    sum += s
                    layers++
                }
                if (both != 0L) {
                    var f = 0.0
                    var n = 0
                    var bits = both
                    while (bits != 0L) {
                        f += valued(java.lang.Long.numberOfTrailingZeros(bits))
                        n++
                        bits = bits and (bits - 1L)
                    }
                    sum += f / n
                    layers++
                }
                return sum / layers
            }
            var z = constant + title * t.alike + titleWithin * t.within + titleHolding * t.holding
            if (a != null) z += authors * a.alike + authored + authorsWithin * a.within + authorsHolding * a.holding
            if (hasDescription) z += description * d + described
            if (hasSize) z += size * s + sized
            if (sameAuthor) z += author
            z += texts.of(other)
            var bits = both
            while (bits != 0L) {
                val k = java.lang.Long.numberOfTrailingZeros(bits)
                z += facet[k] * valued(k) + faceted[k]
                bits = bits and (bits - 1L)
            }
            return z
        }

        /**
         * The numbers as the card's kernel reads them, one model after another: the mean's mark, the constant, the
         * title, the description and that both have one, the size and that both have it, one author, the title's two
         * shares, the authors' names, that both have some and their two shares, the titles' vectors and that both have
         * one, an author in part one, of every text compared letter by letter ([LetteredText]) its weight and that both
         * have it, the manners and that both have them of one language, then of every facet its weight and that both
         * have it.
         */
        fun flat(): FloatArray =
            floatArrayOf(
                if (mean) 1f else 0f,
                constant.toFloat(),
                title.toFloat(),
                description.toFloat(),
                described.toFloat(),
                size.toFloat(),
                sized.toFloat(),
                author.toFloat(),
                titleWithin.toFloat(),
                titleHolding.toFloat(),
                authors.toFloat(),
                authored.toFloat(),
                authorsWithin.toFloat(),
                authorsHolding.toFloat(),
                texts.titleVector.toFloat(),
                texts.titled.toFloat(),
                texts.partlyAuthor.toFloat(),
            ) +
                FloatArray(LETTERED * 2) {
                    if (it % 2 == 0) texts.letters[it / 2].toFloat() else texts.lettered[it / 2].toFloat()
                } +
                floatArrayOf(texts.manner.toFloat(), texts.mannered.toFloat()) +
                FloatArray(facet.size * 2) { if (it % 2 == 0) facet[it / 2].toFloat() else faceted[it / 2].toFloat() }
    }

    companion object {
        /** The feature every pair has, of value one: no feature of a kind of pairs is named so. */
        const val CONSTANT = "constant"

        // The features of the pairs of works as the search's kernels read them ([WorkPairs])
        const val TITLE = WorkPairs.TITLE
        const val TITLE_WITHIN = WorkPairs.TITLE_WITHIN
        const val TITLE_HOLDING = WorkPairs.TITLE_HOLDING
        const val AUTHORS = WorkPairs.AUTHORS
        const val AUTHORS_WITHIN = WorkPairs.AUTHORS_WITHIN
        const val AUTHORS_HOLDING = WorkPairs.AUTHORS_HOLDING
        const val DESCRIPTION = WorkPairs.DESCRIPTION
        const val SIZE = WorkPairs.SIZE
        const val SAME_AUTHOR = WorkPairs.SAME_AUTHOR
        const val PARTLY_SAME_AUTHOR = WorkPairs.PARTLY_SAME_AUTHOR
        const val TITLE_VECTOR = WorkPairs.TITLE_VECTOR
        const val MANNER = WorkPairs.MANNER

        /** The numbers of a model before its facets' in [Laid.flat]. */
        val FLAT_HEAD = 19 + 2 * LETTERED

        fun letters(text: LetteredText) = WorkPairs.letters(text)

        fun facet(family: String) = WorkPairs.facet(family)

        fun has(feature: String) = WorkPairs.has(feature)

        const val SITES = WorkPairs.SITES
        const val SITES_APART = WorkPairs.SITES_APART

        fun sites(site: String, other: String) = WorkPairs.sites(site, other)

        private const val STEPS = 50

        fun sigmoid(z: Double): Double = 1.0 / (1.0 + exp(-z))

        /**
         * The model of the [pairs] of the [layout] by the user's word on each ([said]: true — of the kind, false — not,
         * null — not said): a pair said of the kind weighs 1, labelled 1; one said not weighs 1, labelled 0; a pair not
         * answered on — nearly every pair a search keeps is not of the kind — labelled 0 and weighing as much as an
         * unanswered one is likely not of it, by the rule of succession over the answers: (not + 1) / (answered + 2).
         * Its features every one any pair has. Newton's steps of the penalized log-likelihood, the constant not
         * penalized. Its score made a chance by the answers ([calibrated]). Null when no pair is said to be of the
         * kind.
         */
        fun fit(layout: PairLayout, pairs: List<PairFeatures>, said: List<Boolean?>): Logistic? {
            require(said.size == pairs.size) { "${said.size} words on ${pairs.size} pairs" }
            if (said.none { it == true }) return null
            val rows = PairRows.of(layout, pairs)
            val words =
                ByteArray(said.size) {
                    when (said[it]) {
                        true -> PairRows.YES
                        false -> PairRows.NO
                        null -> PairRows.UNSAID
                    }
                }
            val w = weights(rows, words, DoubleArray(rows.names.size))
            return Logistic(rows.names.indices.associate { rows.names[it] to w[it] }, calibrated(rows, words, w))
        }

        /**
         * The weights of the [rows] by the [words] on them, Newton's steps from [from]; a pair not answered weighing
         * (not + 1) / (answered + 2) of the answers among the [words].
         */
        private fun weights(rows: PairRows, words: ByteArray, from: DoubleArray): DoubleArray {
            val yes = words.count { it == PairRows.YES }
            val no = words.count { it == PairRows.NO }
            val lack = (no + 1.0) / (yes + no + 2.0)
            val w = from.copyOf()
            var steps = 0
            var moved = Double.POSITIVE_INFINITY
            while (steps++ < STEPS && moved >= MOVED) moved = rows.step(w, words, lack)
            return w
        }

        /**
         * The [Calibration] of the model [w] by the answered pairs of the [rows]: every one scored by the model fitted
         * without it — the answered dealt into [FOLDS], each fold left out in its turn ([PairRows.HELD]), its model's
         * steps from [w] —, then the chance of the scores fitted on what the user said.
         */
        private fun calibrated(rows: PairRows, words: ByteArray, w: DoubleArray): Calibration {
            val answered = words.indices.filter { words[it] != PairRows.UNSAID }
            val z = DoubleArray(answered.size)
            for (fold in 0 until minOf(FOLDS, answered.size)) {
                val held = answered.indices.filter { it % FOLDS == fold }
                val training = words.copyOf()
                held.forEach { training[answered[it]] = PairRows.HELD }
                val without = weights(rows, training, w)
                held.forEach { z[it] = rows.logit(without, answered[it]) }
            }
            return Calibration.fit(z, BooleanArray(answered.size) { words[answered[it]] == PairRows.YES })
        }

        /** A step of the weights small enough for the fitting to end. */
        private const val MOVED = 1e-6

        /** The parts the answered pairs are dealt into, each scored by the model of the others. */
        private const val FOLDS = 5

        /** The calibration's numbers in [pack], among the weights: no feature is named so. */
        private const val SHIFT = "calibration.shift"
        private const val SLOPE = "calibration.slope"

        /**
         * The weights of [bytes] written by [pack]; null of bytes of no weight. A model kept with no calibration: none.
         */
        fun read(bytes: ByteArray): Logistic? {
            val all =
                String(bytes, Charsets.UTF_8)
                    .lines()
                    .filter { '=' in it }
                    .associate { it.substringBeforeLast('=') to it.substringAfterLast('=').toDouble() }
            val weights = all - setOf(SHIFT, SLOPE)
            if (weights.isEmpty()) return null
            return Logistic(
                weights,
                Calibration(all[SHIFT] ?: Calibration.NONE.shift, all[SLOPE] ?: Calibration.NONE.slope),
            )
        }
    }
}
