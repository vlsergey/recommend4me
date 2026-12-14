package io.github.vlsergey.recommend4me.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import io.github.vlsergey.recommend4me.database.StoredAsJson
import io.github.vlsergey.recommend4me.interest.Interest
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.matrix.Matrix
import io.github.vlsergey.recommend4me.scorer.RankingTask

/**
 * What a feature adds to a work's score, in points of 0..10; for a categorical feature against the average work of the
 * catalogue — so a liked tag the work does NOT have ([present] false) shows as what its absence costs. What the user is
 * shown of it ([FeatureLabel]) is told when it is shown, by the names of the moment: a model kept before its label was
 * dropped from here is read all the same.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class Contribution(val feature: String, val contribution: Double, val present: Boolean = true)

/** A [contribution] with what the user is shown of its feature. */
data class LabelledContribution(val contribution: Contribution, val label: FeatureLabel)

/**
 * The out-of-fold quality of the ranking without one part of the input ([part]: as in [ContributionGroup]), of
 * [features] columns.
 */
class PartWorth(val part: String, val labelKey: String, val features: Int, val metrics: RankingMetrics?)

/**
 * The out-of-fold quality of the ranking on everything, and without every part in turn — the most needed part first.
 */
class ModelWorth(val scorer: String, val full: RankingMetrics?, val grades: Int, val parts: List<PartWorth>)

/**
 * A group of the input ([ColumnGroup]) by the key of its label, of [columns] columns, and the weight chosen of it on
 * every grade.
 */
class WeighedGroup(val part: String, val labelKey: String, val columns: Int, val weight: Double)

/**
 * Whether weighing the parts would rank better ([GroupWeights.nested]), fold by fold, and the weights on every grade
 * with their quality.
 */
class Weighing(
    val scorer: String,
    val grades: Int,
    val groups: List<WeighedGroup>,
    val folds: List<GroupWeights.NestedFold>,
    val onAll: RankingMetrics?,
)

/**
 * What a part of a work's input moves its score by as a whole — a facet, the pictures, a text — and every feature in
 * it.
 */
@StoredAsJson
data class ContributionGroup(
    val part: String,
    val labelKey: String,
    val contribution: Double,
    val features: List<LabelledContribution>,
)

/** Everything about a trained model but its scorer's state; kept as JSON beside it. */
@StoredAsJson
data class ModelMeta(
    val scorer: String,
    /** The scorer's parameter, chosen by cross-validation. */
    val parameter: Double,
    val categorical: List<String>,
    /**
     * Share of the catalogue's items with every [categorical] feature: the average work the explanation compares with.
     */
    val categoricalShare: FloatArray,
    /** Centre and spread of every vector block the model was trained with. */
    val vectorCenters: Map<String, FloatArray>,
    val vectorSpreads: Map<String, Float>,
    val numbers: Map<String, NumberSpread>,
    /** How the scorer's scores become 0..10: see [Scale]. */
    val scoreMean: Double,
    val scoreSd: Double,
    val ladder: Map<Int, Double>,
    val trainedAtMillis: Long,
    /** How many grades of every value, 1..5, the model was trained on. */
    val ratingCounts: IntArray,
    val metrics: RankingMetrics?,
    val candidates: List<RankingResult>,
    val topPositive: List<Contribution>,
    val topNegative: List<Contribution>,
    val textEncoder: String?,
    val imageEncoder: String?,
    /**
     * How long the training took, the measuring of its parameter's candidates with it; none of a model trained before
     * it was kept.
     */
    val trainMillis: Long? = null,
    /**
     * The tops of the languages the manners it learnt of were read by, packed ([LanguageSnapshot]): every scoring of it
     * reads them, not those made since; none of a model trained before they were kept.
     */
    val languageTops: Map<String, ByteArray> = emptyMap(),
) {
    fun scale() = Scale(scoreMean, scoreSd, ladder)

    /** The tops of the languages its scorings read the manners by. */
    fun languages() = LanguageSnapshot.unpack(languageTops)

    fun layout() =
        FeatureLayout(
            categorical,
            vectorCenters.mapValues { (key, center) -> VectorSpread(center, vectorSpreads.getValue(key)) },
            numbers,
        )

    /** What the model says the average work is, as counted when it was trained: no work read for it. */
    fun averages() =
        Averages(
            vectorCenters.mapValues { (key, center) -> VectorSpread(center, vectorSpreads.getValue(key)) },
            numbers,
            categorical.indices
                .filter { it < categoricalShare.size }
                .associate { categorical[it] to categoricalShare[it] },
        )
}

/**
 * The model of interest — how interesting the user finds a work at all — but its scorer's state; kept as JSON beside
 * it. Its scores are standardised as on its training rows and placed on the interest of 0..1 by the [ladder] of its
 * levels ([Interest.LEVELS]), as the grades' on 0..10: the lowest level's centre 0, the highest's 1 ([interest]).
 */
@StoredAsJson
data class InterestMeta(
    val scorer: String,
    val parameter: Double,
    val categorical: List<String>,
    val vectorCenters: Map<String, FloatArray>,
    val vectorSpreads: Map<String, Float>,
    val numbers: Map<String, NumberSpread>,
    val scoreMean: Double,
    val scoreSd: Double,
    /** Where every level of interest lies on the standardised line, of the works marked so out of fold. */
    val ladder: Map<Int, Double>,
    val trainedAtMillis: Long,
    /** How many works it learnt of every level of interest. */
    val levels: Map<Int, Int>,
    /** Out-of-fold. */
    val metrics: RankingMetrics?,
    /**
     * Every value of the scorer's parameter measured, as of the grade model ([ModelMeta.candidates]); none of a model
     * trained before they were kept.
     */
    val candidates: List<RankingResult> = emptyList(),
    /** How long the training took; none of a model trained before it was kept. */
    val trainMillis: Long? = null,
    /** The tops of the languages the manners it learnt of were read by, packed, as of the model of the grades. */
    val languageTops: Map<String, ByteArray> = emptyMap(),
) {
    fun layout() =
        FeatureLayout(
            categorical,
            vectorCenters.mapValues { (key, center) -> VectorSpread(center, vectorSpreads.getValue(key)) },
            numbers,
        )

    /** Where the model places the neutral level on the interest of 0..1; none of a model that learnt no neutral. */
    fun neutral(): Double? = Scale(scoreMean, scoreSd, ladder, 1.0).grades()[Interest.NEUTRAL]

    /** The interest of 0..1 of the score [raw] of a work: within it, a work past the extreme levels at their place. */
    fun interest(raw: Double): Double = Scale(scoreMean, scoreSd, ladder, 1.0).score(raw).coerceIn(0.0, 1.0)
}

/** What the interface shows about the model of a content type. */
data class ModelSummary(
    val meta: ModelMeta?,
    val training: Boolean,
    val stale: Boolean,
    val textEncoderReady: Boolean,
    val imageEncoderReady: Boolean,
    val scorer: String?,
    /** How many grades of every value, 1..5, there are now. */
    val ratingCounts: IntArray,
)

/** A scorer's quality on the current grades. */
/** The rows a scorer is cross-validated on, as a fold sees them ([xFor]), and how many grades they are. */
class MeasuringInput(val task: RankingTask, val xFor: ((Set<Long>) -> Matrix)?, val grades: Int)
